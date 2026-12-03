package com.calin.antenamundo.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.audiofx.Equalizer
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.calin.antenamundo.R
import com.calin.antenamundo.alarm.AlarmScheduler
import com.calin.antenamundo.app
import com.calin.antenamundo.data.AppSettings
import com.calin.antenamundo.data.EqPresets
import com.calin.antenamundo.data.Episode
import com.calin.antenamundo.data.Station
import com.calin.antenamundo.data.StationQuery
import com.calin.antenamundo.data.USER_AGENT
import com.calin.antenamundo.data.deviceCountry
import com.calin.antenamundo.ui.MainActivity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * El corazón de la app: reproduce en segundo plano, muestra los controles en la
 * notificación y la pantalla bloqueada, atiende audífonos/Bluetooth y alimenta Android Auto.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var player: ExoPlayer
    private var session: MediaLibrarySession? = null
    private var equalizer: Equalizer? = null
    private var settings = AppSettings()
    private var retries = 0
    private var retryJob: Job? = null
    private var sleepJob: Job? = null
    private var alarmTone: Ringtone? = null
    private var alarmMode = false
    private var lastSearch: Pair<String, List<Station>>? = null
    private val cache = mutableMapOf<String, Station>()
    private val episodeCache = mutableMapOf<String, Episode>()

    private val library get() = app.library
    private val api get() = app.api
    private val podcastApi get() = app.podcasts

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus= */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 60_000, 2_500, 5_000)
                    .build()
            )
            .build()

        val audioSession = getSystemService(AudioManager::class.java).generateAudioSessionId()
        player.audioSessionId = audioSession
        equalizer = runCatching { Equalizer(0, audioSession).apply { enabled = true } }.getOrNull()
        player.addListener(playerListener)

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .build()
            .also { addSession(it) } // notificación y controles aunque la app esté cerrada (ej. despertador)

        scope.launch {
            library.settings.collect { s ->
                settings = s
                player.setHandleAudioBecomingNoisy(s.pauseOnDisconnect)
                applyEqualizer(s.eqPreset)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_ALARM) {
            startAlarmForeground()
            scope.launch { startAlarm() }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /** Si cierras la app desde recientes, la radio sigue sonando (como Spotify). */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        stopAlarmTone()
        scope.cancel()
        equalizer?.release()
        equalizer = null
        session?.run {
            player.release()
            release()
        }
        session = null
        PlaybackStatus.sleepEndsAt.value = 0L
        super.onDestroy()
    }

    // ---------- Reconexión automática y registro de escuchas ----------

    private val playerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            if (alarmMode) startAlarmTone()
            if (!settings.autoReconnect || retries >= MAX_RETRIES) return
            retries++
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(2_000L * retries)
                player.prepare()
                player.play()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) {
                retries = 0
                if (alarmMode) stopAlarmTone()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retries = 0
            retryJob?.cancel()
            mediaItem?.toEpisode()?.let { episodeCache[it.mediaId] = it }
            val station = mediaItem?.toStation() ?: return
            cache[station.id] = station
            scope.launch { library.addRecent(station) }
            scope.launch(Dispatchers.IO) { api.reportClick(station.id) }
        }
    }

    // ---------- Ecualizador ----------

    private fun applyEqualizer(preset: String) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            for (band in 0 until eq.numberOfBands.toInt()) {
                val hz = eq.getCenterFreq(band.toShort()) / 1000
                val level = (EqPresets.gainDb(preset, hz) * 100).toInt().coerceIn(min, max)
                eq.setBandLevel(band.toShort(), level.toShort())
            }
        }
    }

    // ---------- Temporizador para dormir ----------

    private fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        player.volume = 1f
        if (minutes <= 0) {
            PlaybackStatus.sleepEndsAt.value = 0L
            return
        }
        val total = minutes * 60_000L
        PlaybackStatus.sleepTotalMs.value = total
        PlaybackStatus.sleepEndsAt.value = System.currentTimeMillis() + total
        sleepJob = scope.launch {
            val fade = if (settings.sleepFade) minOf(60_000L, total) else 0L
            delay(total - fade)
            if (fade > 0) {
                val steps = 30
                for (i in 1..steps) {
                    player.volume = 1f - i / steps.toFloat()
                    delay(fade / steps)
                }
            }
            player.pause()
            player.volume = 1f
            PlaybackStatus.sleepEndsAt.value = 0L
        }
    }

    // ---------- Despertador ----------

    private fun startAlarmForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(ALARM_CHANNEL, "Despertador", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, ALARM_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_antena)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Despertando con tu radio…")
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(
            this,
            ALARM_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    private suspend fun startAlarm() {
        val config = library.alarm.first()
        AlarmScheduler.schedule(this, config) // deja programado el siguiente día
        val station = config.station
            ?: runCatching { api.search(StationQuery(countryCode = deviceCountry(), limit = 1)).firstOrNull() }.getOrNull()
        if (station == null) {
            startAlarmTone()
            return
        }
        alarmMode = true
        ensureAudible()
        cache[station.id] = station
        player.setMediaItem(station.toMediaItem())
        player.volume = if (config.rampUp) 0.15f else 1f
        player.prepare()
        player.play()
        if (config.rampUp) {
            scope.launch {
                for (i in 1..24) {
                    delay(5_000)
                    player.volume = (0.15f + i * (0.85f / 24)).coerceAtMost(1f)
                }
            }
        }
        scope.launch {
            delay(30_000)
            if (player.playbackState != Player.STATE_READY) startAlarmTone()
        }
        scope.launch {
            delay(10 * 60_000L)
            alarmMode = false
        }
    }

    private fun ensureAudible() {
        runCatching {
            val am = getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) < max / 3) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, max / 2, 0)
            }
        }
    }

    /** Tono de respaldo por si la radio no conecta (sin internet, emisora caída...). */
    private fun startAlarmTone() {
        if (alarmTone?.isPlaying == true) return
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        alarmTone = RingtoneManager.getRingtone(this, uri)?.apply {
            audioAttributes = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                .build()
            if (Build.VERSION.SDK_INT >= 28) isLooping = true
            play()
        }
        PlaybackStatus.alarmRinging.value = alarmTone != null
        scope.launch {
            delay(60_000)
            stopAlarmTone()
        }
    }

    private fun stopAlarmTone() {
        alarmTone?.stop()
        alarmTone = null
        PlaybackStatus.alarmRinging.value = false
    }

    // ---------- Android Auto, asistente de voz y controles externos ----------

    private suspend fun resolveStation(id: String): Station? =
        cache[id]
            ?: library.findStation(id)
            ?: runCatching { api.byIds(listOf(id)).firstOrNull() }.getOrNull()

    private suspend fun safeSearch(q: StationQuery): List<Station> =
        runCatching { api.search(q) }.getOrElse { emptyList() }

    private fun List<Station>.toItems(): List<MediaItem> = map { s ->
        cache[s.id] = s
        s.toMediaItem()
    }

    private fun List<Episode>.toEpisodeItems(): List<MediaItem> = map { e ->
        episodeCache[e.mediaId] = e
        e.toMediaItem()
    }

    private suspend fun followedPodcastEpisodes(podcastId: Long): List<MediaItem> {
        val podcast = library.followedPodcasts.first().firstOrNull { it.id == podcastId }
            ?: podcastApi.cached(podcastId)
            ?: return emptyList()
        return runCatching { podcastApi.feed(podcast).episodes.take(50).toEpisodeItems() }.getOrElse { emptyList() }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(SessionCommand(CMD_SLEEP, Bundle.EMPTY))
                .add(SessionCommand(CMD_STOP_ALARM, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_SLEEP -> setSleepTimer(args.getInt(ARG_MINUTES, 0))
                CMD_STOP_ALARM -> {
                    stopAlarmTone()
                    alarmMode = false
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future {
            val out = mutableListOf<MediaItem>()
            for (item in mediaItems) {
                val episode = item.toEpisode() ?: episodeCache[item.mediaId]
                if (episode != null) {
                    episodeCache[episode.mediaId] = episode
                    out += episode.toMediaItem()
                    continue
                }
                val query = item.requestMetadata.searchQuery
                val station = when {
                    item.mediaId.isNotBlank() -> item.toStation() ?: resolveStation(item.mediaId)
                    !query.isNullOrBlank() -> safeSearch(StationQuery(name = query, limit = 5)).firstOrNull()
                    else -> library.recents.first().firstOrNull()
                }
                if (station != null) {
                    cache[station.id] = station
                    out += station.toMediaItem()
                }
            }
            out
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val items = library.recents.first().take(20).toItems()
            MediaSession.MediaItemsWithStartPosition(
                items,
                if (items.isEmpty()) C.INDEX_UNSET else 0,
                C.TIME_UNSET,
            )
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(folderItem(ROOT, getString(R.string.app_name)), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val items: List<MediaItem> = when {
                parentId == ROOT -> listOf(
                    folderItem(NODE_FAVORITES, "Favoritas"),
                    folderItem(NODE_RECENTS, "Recientes"),
                    folderItem(NODE_LOCAL, "Populares cerca"),
                    folderItem(NODE_WORLD, "Top mundial"),
                    folderItem(NODE_PODCASTS, "Podcasts", type = MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS),
                ) + library.lists.first().map { folderItem(NODE_LIST_PREFIX + it.id, it.name) }
                parentId == NODE_FAVORITES -> library.favorites.first().toItems()
                parentId == NODE_RECENTS -> library.recents.first().toItems()
                parentId == NODE_LOCAL -> safeSearch(StationQuery(countryCode = deviceCountry(), limit = 40)).toItems()
                parentId == NODE_WORLD -> safeSearch(StationQuery(limit = 40)).toItems()
                parentId == NODE_PODCASTS -> library.followedPodcasts.first().map {
                    folderItem(NODE_PODCAST_PREFIX + it.id, it.title, it.artwork, MediaMetadata.MEDIA_TYPE_PODCAST)
                }
                parentId.startsWith(NODE_PODCAST_PREFIX) ->
                    parentId.removePrefix(NODE_PODCAST_PREFIX).toLongOrNull()?.let { followedPodcastEpisodes(it) }.orEmpty()
                parentId.startsWith(NODE_LIST_PREFIX) -> library.lists.first()
                    .firstOrNull { it.id == parentId.removePrefix(NODE_LIST_PREFIX) }
                    ?.stations.orEmpty()
                    .toItems()
                else -> emptyList()
            }
            LibraryResult.ofItemList(items, params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val episode = episodeCache[mediaId]
            val station = if (episode == null) resolveStation(mediaId) else null
            if (episode != null) {
                LibraryResult.ofItem(episode.toMediaItem(), null)
            } else if (station != null) {
                LibraryResult.ofItem(station.toMediaItem(), null)
            } else {
                LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            scope.launch {
                val results = safeSearch(StationQuery(name = query, limit = 30))
                lastSearch = query to results
                session.notifySearchResultChanged(browser, query, results.size, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val results = lastSearch?.takeIf { it.first == query }?.second
                ?: safeSearch(StationQuery(name = query, limit = 30))
            LibraryResult.ofItemList(results.toItems(), params)
        }
    }

    companion object {
        const val ACTION_ALARM = "com.calin.antenamundo.action.ALARM"
        const val CMD_SLEEP = "antena.sleep"
        const val CMD_STOP_ALARM = "antena.stop_alarm"
        const val ARG_MINUTES = "minutes"

        private const val MAX_RETRIES = 6
        private const val ALARM_CHANNEL = "alarm"
        private const val ALARM_NOTIFICATION_ID = 1001 // mismo id que usa Media3, así la reemplaza

        private const val ROOT = "root"
        private const val NODE_FAVORITES = "favorites"
        private const val NODE_RECENTS = "recents"
        private const val NODE_LOCAL = "local"
        private const val NODE_WORLD = "world"
        private const val NODE_LIST_PREFIX = "list:"
        private const val NODE_PODCASTS = "podcasts"
        private const val NODE_PODCAST_PREFIX = "pod:"
    }
}
