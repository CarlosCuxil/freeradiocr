package com.calin.antenamundo.data

import android.text.Html
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class Podcast(
    val id: Long,
    val title: String,
    val author: String = "",
    val artwork: String = "",
    val feedUrl: String = "",
    val genre: String = "",
)

@Serializable
data class Episode(
    val id: String,
    val podcastId: Long,
    val podcastTitle: String,
    val title: String,
    val audioUrl: String,
    val artwork: String = "",
    val description: String = "",
    val pubDate: Long = 0,
    val durationSec: Long = 0,
) {
    val mediaId: String get() = "ep:$id"
}

data class PodcastFeed(val description: String, val episodes: List<Episode>)

// ---------- Respuestas de Apple (solo los campos que usamos)

@Serializable
private data class AppleSearchResponse(val results: List<AppleCollection> = emptyList())

@Serializable
private data class AppleCollection(
    val collectionId: Long = 0,
    val collectionName: String = "",
    val artistName: String = "",
    val feedUrl: String = "",
    val artworkUrl600: String = "",
    val artworkUrl100: String = "",
    val primaryGenreName: String = "",
)

@Serializable
private data class AppleTopResponse(val feed: AppleTopFeed = AppleTopFeed())

@Serializable
private data class AppleTopFeed(val results: List<AppleTopItem> = emptyList())

@Serializable
private data class AppleTopItem(
    val id: String = "",
    val name: String = "",
    val artistName: String = "",
    val artworkUrl100: String = "",
    val genres: List<AppleGenre> = emptyList(),
)

@Serializable
private data class AppleGenre(val name: String = "")

/**
 * Podcasts gratis y legales: el directorio público de Apple Podcasts para buscar y ver
 * los más escuchados por país, y el RSS oficial de cada podcast para los episodios.
 */
class PodcastApi(private val client: OkHttpClient) {

    private val feedCache = ConcurrentHashMap<Long, PodcastFeed>()
    private val known = ConcurrentHashMap<Long, Podcast>()

    fun remember(p: Podcast) {
        val old = known[p.id]
        known[p.id] = if (p.feedUrl.isBlank() && old != null && old.feedUrl.isNotBlank()) p.copy(feedUrl = old.feedUrl) else p
    }

    fun cached(id: Long): Podcast? = known[id]

    suspend fun top(country: String = deviceCountry()): List<Podcast> {
        for (cc in listOf(country.lowercase(Locale.ROOT), "mx", "us").distinct()) {
            val result = runCatching {
                val body = get("https://rss.marketingtools.apple.com/api/v2/$cc/podcasts/top/50/podcasts.json")
                AntenaJson.decodeFromString(AppleTopResponse.serializer(), body).feed.results.mapNotNull { item ->
                    val id = item.id.toLongOrNull() ?: return@mapNotNull null
                    Podcast(
                        id = id,
                        title = item.name,
                        author = item.artistName,
                        artwork = bigArtwork(item.artworkUrl100),
                        genre = item.genres.firstOrNull()?.name.orEmpty(),
                    )
                }
            }.getOrNull()
            if (!result.isNullOrEmpty()) return result.onEach { remember(it) }
        }
        throw IOException("No se pudo cargar el top de podcasts")
    }

    suspend fun search(term: String, country: String = deviceCountry()): List<Podcast> {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("media", "podcast")
            .addQueryParameter("entity", "podcast")
            .addQueryParameter("term", term)
            .addQueryParameter("country", country.lowercase(Locale.ROOT))
            .addQueryParameter("limit", "40")
            .build()
            .toString()
        return AntenaJson.decodeFromString(AppleSearchResponse.serializer(), get(url)).results
            .filter { it.collectionId != 0L && it.feedUrl.isNotBlank() }
            .map { it.toPodcast() }
            .onEach { remember(it) }
    }

    suspend fun lookup(id: Long): Podcast? {
        val body = get("https://itunes.apple.com/lookup?id=$id&entity=podcast")
        return AntenaJson.decodeFromString(AppleSearchResponse.serializer(), body).results
            .firstOrNull { it.collectionId == id }
            ?.toPodcast()
            ?.also { remember(it) }
    }

    /** Descarga y lee el RSS del podcast. */
    suspend fun feed(podcast: Podcast, forceRefresh: Boolean = false): PodcastFeed {
        if (!forceRefresh) feedCache[podcast.id]?.let { return it }
        val withFeed = if (podcast.feedUrl.isNotBlank()) podcast else (known[podcast.id]?.takeIf { it.feedUrl.isNotBlank() } ?: lookup(podcast.id))
        val feedUrl = withFeed?.feedUrl ?: throw IOException("Este podcast no tiene RSS público")
        val xml = get(feedUrl)
        val parsed = withContext(Dispatchers.Default) { parseFeed(xml, podcast.copy(feedUrl = feedUrl)) }
        feedCache[podcast.id] = parsed
        return parsed
    }

    private fun AppleCollection.toPodcast() = Podcast(
        id = collectionId,
        title = collectionName,
        author = artistName,
        artwork = artworkUrl600.ifBlank { bigArtwork(artworkUrl100) },
        feedUrl = feedUrl,
        genre = primaryGenreName,
    )

    private fun bigArtwork(url: String) = url.replace("100x100bb", "600x600bb")

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body?.string().orEmpty()
        }
    }

    private fun parseFeed(xml: String, podcast: Podcast): PodcastFeed {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(xml.reader())

        var channelImage = podcast.artwork
        var channelDescription = ""
        val episodes = mutableListOf<Episode>()

        var inItem = false
        var title = ""
        var audio = ""
        var guid = ""
        var date = 0L
        var duration = 0L
        var image = ""
        var description = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && episodes.size < MAX_EPISODES) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "item" -> {
                        inItem = true
                        title = ""; audio = ""; guid = ""; date = 0L; duration = 0L; image = ""; description = ""
                    }
                    "enclosure" -> if (inItem) audio = parser.getAttributeValue(null, "url").orEmpty()
                    "itunes:image" -> {
                        val href = parser.getAttributeValue(null, "href").orEmpty()
                        if (inItem) image = href else if (href.isNotBlank()) channelImage = href
                    }
                    "title" -> if (inItem) title = readText(parser)
                    "guid" -> if (inItem) guid = readText(parser)
                    "pubDate" -> if (inItem) date = parseDate(readText(parser))
                    "itunes:duration" -> if (inItem) duration = parseDuration(readText(parser))
                    "description", "itunes:summary", "content:encoded" -> {
                        val text = readText(parser)
                        if (inItem) {
                            if (description.isBlank()) description = cleanHtml(text)
                        } else if (channelDescription.isBlank()) {
                            channelDescription = cleanHtml(text)
                        }
                    }
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "item") {
                inItem = false
                if (audio.isNotBlank()) {
                    episodes += Episode(
                        id = (guid.ifBlank { audio }).hashCode().toUInt().toString(16) + "-" + podcast.id,
                        podcastId = podcast.id,
                        podcastTitle = podcast.title,
                        title = title.trim().ifBlank { "Episodio" },
                        audioUrl = audio,
                        artwork = image.ifBlank { channelImage },
                        description = description.take(1200),
                        pubDate = date,
                        durationSec = duration,
                    )
                }
            }
            event = parser.next()
        }
        return PodcastFeed(channelDescription.take(1500), episodes)
    }

    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (parser.next()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> sb.append(parser.text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
        return sb.toString().trim()
    }

    private fun parseDate(raw: String): Long =
        runCatching { ZonedDateTime.parse(raw.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
            .getOrDefault(0L)

    private fun parseDuration(raw: String): Long {
        val parts = raw.trim().split(':').mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            1 -> parts[0]
            2 -> parts[0] * 60 + parts[1]
            3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
            else -> 0L
        }
    }

    private fun cleanHtml(raw: String): String =
        Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString()
            .replace(Regex("\\s+\\n"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()

    private companion object {
        const val MAX_EPISODES = 200
    }
}

fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return if (h > 0) "${h} h ${m} min" else "$m min"
}
