package com.calin.antenamundo.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

const val USER_AGENT = "AntenaMundo/1.0 (Android)"

data class StationQuery(
    val name: String? = null,
    val countryCode: String? = null,
    val tag: String? = null,
    val language: String? = null,
    val order: String = "clickcount",
    val reverse: Boolean = true,
    val hideBroken: Boolean = true,
    val minBitrate: Int? = null,
    val hasGeo: Boolean = false,
    val limit: Int = 60,
    val offset: Int = 0,
)

/**
 * Cliente del catálogo mundial gratuito de Radio Browser (https://www.radio-browser.info).
 * No necesita API key. Usa varios servidores espejo y cambia de servidor si uno falla.
 */
class RadioApi(private val client: OkHttpClient) {

    private val fallbackHosts = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://fi1.api.radio-browser.info",
    )

    @Volatile
    private var host: String? = null

    private val stationsSerializer = ListSerializer(Station.serializer())

    suspend fun search(q: StationQuery): List<Station> {
        val params: Map<String, String?> = linkedMapOf(
            "name" to q.name,
            "countrycode" to q.countryCode,
            "tag" to q.tag,
            "language" to q.language,
            "order" to q.order,
            "reverse" to q.reverse.toString(),
            "hidebroken" to q.hideBroken.toString(),
            "bitrateMin" to q.minBitrate?.toString(),
            "has_geo_info" to if (q.hasGeo) "true" else null,
            "limit" to q.limit.toString(),
            "offset" to q.offset.toString(),
        )
        return decode(get("/json/stations/search", params), stationsSerializer)
            .filter { it.streamUrl.isNotBlank() }
            .distinctBy { it.id }
    }

    /** "Viaje sorpresa": una radio al azar, pero que tenga oyentes y logo si es posible. */
    suspend fun random(countryCode: String? = null): Station? {
        val pool = search(StationQuery(countryCode = countryCode, order = "random", limit = 30))
        return pool.sortedWith(
            compareByDescending<Station> { it.favicon.isNotBlank() }.thenByDescending { it.clickCount }
        ).take(5).randomOrNull()
    }

    suspend fun countries(): List<Country> =
        decode(
            get("/json/countries", mapOf("order" to "stationcount", "reverse" to "true", "hidebroken" to "true")),
            ListSerializer(Country.serializer()),
        ).filter { it.code.isNotBlank() && it.stationCount > 0 }.distinctBy { it.code.uppercase() }

    suspend fun tags(limit: Int = 200): List<Tag> =
        decode(
            get(
                "/json/tags",
                mapOf("order" to "stationcount", "reverse" to "true", "hidebroken" to "true", "limit" to limit.toString()),
            ),
            ListSerializer(Tag.serializer()),
        ).filter { it.name.isNotBlank() }.distinctBy { it.name }

    suspend fun languages(limit: Int = 150): List<Language> =
        decode(
            get(
                "/json/languages",
                mapOf("order" to "stationcount", "reverse" to "true", "hidebroken" to "true", "limit" to limit.toString()),
            ),
            ListSerializer(Language.serializer()),
        ).filter { it.name.isNotBlank() }.distinctBy { it.name }

    suspend fun byIds(ids: List<String>): List<Station> =
        if (ids.isEmpty()) emptyList()
        else decode(get("/json/stations/byuuid", mapOf("uuids" to ids.joinToString(","))), stationsSerializer)

    /** Le avisa al catálogo que alguien escuchó la emisora (así lo pide Radio Browser). */
    suspend fun reportClick(id: String) {
        runCatching { get("/json/url/$id", emptyMap()) }
    }

    private suspend fun get(path: String, params: Map<String, String?>): String = withContext(Dispatchers.IO) {
        var lastError: IOException? = null
        for (attempt in 0 until 3) {
            val base = if (attempt == 0) currentHost() else fallbackHosts[attempt % fallbackHosts.size].also { host = it }
            val url = (base + path).toHttpUrl().newBuilder().apply {
                params.forEach { (key, value) -> if (!value.isNullOrBlank()) addQueryParameter(key, value) }
            }.build()
            try {
                return@withContext execute(Request.Builder().url(url).header("User-Agent", USER_AGENT).build())
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Sin conexión")
    }

    private fun currentHost(): String {
        host?.let { return it }
        val discovered = runCatching {
            val body = execute(
                Request.Builder()
                    .url("https://all.api.radio-browser.info/json/servers")
                    .header("User-Agent", USER_AGENT)
                    .build()
            )
            AntenaJson.decodeFromString(ListSerializer(ServerInfo.serializer()), body)
                .map { it.name.trim() }
                .filter { it.isNotBlank() }
                .map { "https://$it" }
                .distinct()
        }.getOrNull().orEmpty()
        val chosen = discovered.ifEmpty { fallbackHosts }.random()
        host = chosen
        return chosen
    }

    private fun execute(request: Request): String =
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            response.body?.string().orEmpty()
        }

    private fun <T> decode(body: String, serializer: KSerializer<T>): T =
        AntenaJson.decodeFromString(serializer, body)
}
