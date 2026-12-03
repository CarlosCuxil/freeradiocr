package com.calin.antenamundo.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.calin.antenamundo.data.AntenaJson
import com.calin.antenamundo.data.Episode
import com.calin.antenamundo.data.Station
import kotlinx.coroutines.flow.MutableStateFlow

const val EXTRA_STATION = "antena.station"
const val EXTRA_EPISODE = "antena.episode"

/** Estado compartido entre el servicio de reproducción y la interfaz (mismo proceso). */
object PlaybackStatus {
    /** Hora (epoch ms) en que se apaga la radio por el temporizador. 0 = apagado. */
    val sleepEndsAt = MutableStateFlow(0L)

    /** Duración total elegida para el temporizador (para dibujar el anillo). */
    val sleepTotalMs = MutableStateFlow(0L)

    /** true mientras suena el tono de respaldo del despertador. */
    val alarmRinging = MutableStateFlow(false)
}

fun Station.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString(EXTRA_STATION, AntenaJson.encodeToString(Station.serializer(), this@toMediaItem))
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(displayName)
        .setArtist(if (place.isBlank()) displayName else "$displayName · $place")
        .setStation(displayName)
        .setArtworkUri(favicon.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        .setExtras(extras)
        .build()
    val builder = MediaItem.Builder()
        .setMediaId(id)
        .setUri(streamUrl)
        .setMediaMetadata(metadata)
    if (hls == 1 || streamUrl.contains(".m3u8", ignoreCase = true)) {
        builder.setMimeType(MimeTypes.APPLICATION_M3U8)
    }
    return builder.build()
}

fun MediaItem.toStation(): Station? =
    mediaMetadata.extras?.getString(EXTRA_STATION)?.let {
        runCatching { AntenaJson.decodeFromString(Station.serializer(), it) }.getOrNull()
    }

fun Episode.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString(EXTRA_EPISODE, AntenaJson.encodeToString(Episode.serializer(), this@toMediaItem))
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(podcastTitle)
        .setAlbumTitle(podcastTitle)
        .setArtworkUri(artwork.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(audioUrl)
        .setMediaMetadata(metadata)
        .build()
}

fun MediaItem.toEpisode(): Episode? =
    mediaMetadata.extras?.getString(EXTRA_EPISODE)?.let {
        runCatching { AntenaJson.decodeFromString(Episode.serializer(), it) }.getOrNull()
    }

/** Carpeta navegable (la usa Android Auto). */
fun folderItem(
    id: String,
    title: String,
    artwork: String? = null,
    type: Int = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS,
): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtworkUri(artwork?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(type)
                .build()
        )
        .build()
