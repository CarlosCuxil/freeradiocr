package com.calin.antenamundo.ui

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.calin.antenamundo.AntenaApp
import com.calin.antenamundo.alarm.AlarmScheduler
import com.calin.antenamundo.data.AlarmConfig
import com.calin.antenamundo.data.AppSettings
import com.calin.antenamundo.data.Country
import com.calin.antenamundo.data.EPISODE_FINISHED
import com.calin.antenamundo.data.Episode
import com.calin.antenamundo.data.GeoStations
import com.calin.antenamundo.data.Podcast
import com.calin.antenamundo.data.Language
import com.calin.antenamundo.data.Station
import com.calin.antenamundo.data.StationList
import com.calin.antenamundo.data.StationQuery
import com.calin.antenamundo.data.Tag
import com.calin.antenamundo.data.deviceCountry
import com.calin.antenamundo.playback.PlaybackService
import com.calin.antenamundo.playback.toEpisode
import com.calin.antenamundo.playback.toMediaItem
import com.calin.antenamundo.playback.toStation
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Reproductor

data class NowPlaying(
    val station: Station? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val song: String? = null,
    val hasError: Boolean = false,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val episode: Episode? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
) {
    val hasMedia: Boolean get() = station != null || episode != null
}

/** Habla con el servicio de reproducción a través de un MediaController de Media3. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state.asStateFlow()

    private val controllerFuture = MediaController.Builder(
        app,
        SessionToken(app, ComponentName(app, PlaybackService::class.java)),
    ).buildAsync()
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()
    private val library = (app as AntenaApp).library

    init {
        viewModelScope.launch {
            val c = runCatching { controllerFuture.await() }.getOrNull() ?: return@launch
            controller = c
            c.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = refresh(player)

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!isPlaying) saveEpisodeProgress(c)
                }
            })
            refresh(c)
            pending.forEach { it(c) }
            pending.clear()
        }
        // Avance de los episodios: actualiza la barra cada segundo y guarda cada 10 s
        viewModelScope.launch {
            var ticks = 0
            while (true) {
                delay(1_000)
                val c = controller ?: continue
                if (c.currentMediaItem?.toEpisode() == null) continue
                _state.value = _state.value.copy(
                    positionMs = c.currentPosition.coerceAtLeast(0),
                    durationMs = c.duration.takeIf { it > 0 } ?: 0,
                )
                if (c.isPlaying && ++ticks % 10 == 0) saveEpisodeProgress(c)
            }
        }
    }

    private fun saveEpisodeProgress(c: Player) {
        val episode = c.currentMediaItem?.toEpisode() ?: return
        val position = c.currentPosition
        val duration = c.duration.takeIf { it > 0 } ?: (episode.durationSec * 1000)
        if (position <= 0) return
        viewModelScope.launch { library.saveProgress(episode, position, duration) }
    }

    private fun refresh(p: Player) {
        val station = p.currentMediaItem?.toStation()
        val title = p.mediaMetadata.title?.toString()?.trim()
        val song = title?.takeIf {
            it.isNotBlank() && station != null &&
                !it.equals(station.displayName, ignoreCase = true) &&
                !it.equals(station.name.trim(), ignoreCase = true)
        }
        _state.value = NowPlaying(
            station = station,
            isPlaying = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING),
            isBuffering = p.playbackState == Player.STATE_BUFFERING,
            song = song,
            hasError = p.playerError != null,
            hasNext = p.hasNextMediaItem(),
            hasPrevious = p.hasPreviousMediaItem(),
            episode = p.currentMediaItem?.toEpisode(),
            positionMs = p.currentPosition.coerceAtLeast(0),
            durationMs = p.duration.takeIf { it > 0 } ?: 0,
            speed = p.playbackParameters.speed,
        )
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending += block
    }

    /** Reproduce una emisora. queue = la lista desde donde se tocó, para poder pasar a la siguiente. */
    fun play(station: Station, queue: List<Station> = listOf(station)) = withController { c ->
        val list = (if (queue.any { it.id == station.id }) queue else listOf(station) + queue)
            .distinctBy { it.id }
            .take(100)
        val index = list.indexOfFirst { it.id == station.id }.coerceAtLeast(0)
        saveEpisodeProgress(c)
        c.setPlaybackSpeed(1f)
        c.setMediaItems(list.map { it.toMediaItem() }, index, C.TIME_UNSET)
        c.prepare()
        c.play()
    }

    /** Reproduce un episodio desde donde te quedaste. */
    fun playEpisode(episode: Episode, queue: List<Episode> = listOf(episode)) {
        viewModelScope.launch {
            val saved = library.progressOf(episode.id).takeIf { it != EPISODE_FINISHED } ?: 0L
            withController { c ->
                saveEpisodeProgress(c)
                val list = (if (queue.any { it.id == episode.id }) queue else listOf(episode) + queue)
                    .distinctBy { it.id }
                    .take(100)
                val index = list.indexOfFirst { it.id == episode.id }.coerceAtLeast(0)
                c.setMediaItems(list.map { it.toMediaItem() }, index, saved)
                c.prepare()
                c.play()
            }
        }
    }

    fun seekBy(deltaMs: Long) = withController { c ->
        val duration = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0, duration))
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs.coerceAtLeast(0)) }

    fun cycleSpeed() = withController { c ->
        val speeds = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f)
        val i = speeds.indexOfFirst { kotlin.math.abs(it - c.playbackParameters.speed) < 0.01f }
        c.setPlaybackSpeed(speeds[(i + 1) % speeds.size])
    }

    fun togglePlay() = withController { c ->
        val active = c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)
        if (active) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun next() = withController { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }

    fun previous() = withController { if (it.hasPreviousMediaItem()) it.seekToPreviousMediaItem() }

    fun retry() = withController {
        it.prepare()
        it.play()
    }

    fun setSleepTimer(minutes: Int) = withController {
        it.sendCustomCommand(
            SessionCommand(PlaybackService.CMD_SLEEP, Bundle.EMPTY),
            Bundle().apply { putInt(PlaybackService.ARG_MINUTES, minutes) },
        )
    }

    fun stopAlarm() = withController {
        it.sendCustomCommand(SessionCommand(PlaybackService.CMD_STOP_ALARM, Bundle.EMPTY), Bundle.EMPTY)
    }

    override fun onCleared() {
        controller?.let { saveEpisodeProgress(it) }
        MediaController.releaseFuture(controllerFuture)
    }
}

// ---------------------------------------------------------------- Biblioteca

class LibraryViewModel(app: Application) : AndroidViewModel(app) {
    private val lib = (app as AntenaApp).library

    val favorites: StateFlow<List<Station>> = lib.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recents: StateFlow<List<Station>> = lib.recents.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val lists: StateFlow<List<StationList>> = lib.lists.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val settings: StateFlow<AppSettings> = lib.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val alarm: StateFlow<AlarmConfig> = lib.alarm.stateIn(viewModelScope, SharingStarted.Eagerly, AlarmConfig())
    val followedPodcasts: StateFlow<List<Podcast>> = lib.followedPodcasts.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val episodeProgress: StateFlow<Map<String, Long>> = lib.episodeProgress.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val episodesInProgress: StateFlow<List<Episode>> = lib.episodesInProgress.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun toggleFollow(p: Podcast) {
        viewModelScope.launch { lib.toggleFollow(p) }
    }

    fun toggleFavorite(s: Station) {
        viewModelScope.launch { lib.toggleFavorite(s) }
    }

    fun clearRecents() {
        viewModelScope.launch { lib.clearRecents() }
    }

    fun createList(name: String, first: Station? = null) {
        viewModelScope.launch { lib.createList(name, first) }
    }

    fun deleteList(id: String) {
        viewModelScope.launch { lib.deleteList(id) }
    }

    fun addToList(listId: String, s: Station) {
        viewModelScope.launch { lib.addToList(listId, s) }
    }

    fun removeFromList(listId: String, stationId: String) {
        viewModelScope.launch { lib.removeFromList(listId, stationId) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { lib.updateSettings(transform) }
    }

    fun setAlarm(config: AlarmConfig) {
        viewModelScope.launch {
            lib.setAlarm(config)
            AlarmScheduler.schedule(getApplication<Application>(), config)
        }
    }
}

// ---------------------------------------------------------------- Inicio

data class HomeState(
    val country: String = deviceCountry(),
    val geo: List<Pair<Double, Double>> = emptyList(),
    val local: List<Station> = emptyList(),
    val world: List<Station> = emptyList(),
    val loading: Boolean = true,
    val error: Boolean = false,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val api = (app as AntenaApp).api
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = false) }
            val country = _state.value.country
            val local = async { runCatching { api.search(StationQuery(countryCode = country, limit = 20)) }.getOrNull() }
            val world = async { runCatching { api.search(StationQuery(limit = 20)) }.getOrNull() }
            val geo = async { runCatching { GeoStations.load(getApplication<Application>(), api) }.getOrNull() }
            val l = local.await()
            val w = world.await()
            val g = geo.await()
            _state.update {
                it.copy(
                    local = l.orEmpty(),
                    world = w.orEmpty(),
                    geo = g.orEmpty().mapNotNull { s ->
                        val lat = s.geoLat
                        val lon = s.geoLong
                        if (lat != null && lon != null) lat to lon else null
                    },
                    loading = false,
                    error = l == null && w == null,
                )
            }
        }
    }

    suspend fun surprise(): Station? = runCatching { api.random() }.getOrNull()
}

// ---------------------------------------------------------------- Explorar

enum class ExploreTab(val label: String) {
    Stations("Emisoras"),
    Countries("Países"),
    Genres("Géneros"),
    Languages("Idiomas"),
}

data class ExploreState(
    val query: String = "",
    val tab: ExploreTab = ExploreTab.Stations,
    val onlyWorking: Boolean = true,
    val highQuality: Boolean = false,
    val nearMe: Boolean = false,
    val stations: List<Station> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val canLoadMore: Boolean = false,
    val countries: List<Country> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val languages: List<Language> = emptyList(),
)

private data class SearchKey(
    val query: String,
    val tab: ExploreTab,
    val onlyWorking: Boolean,
    val highQuality: Boolean,
    val nearMe: Boolean,
)

@OptIn(FlowPreview::class)
class ExploreViewModel(app: Application) : AndroidViewModel(app) {
    private val api = (app as AntenaApp).api
    private val _state = MutableStateFlow(ExploreState())
    val state: StateFlow<ExploreState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state
                .map { SearchKey(it.query.trim(), it.tab, it.onlyWorking, it.highQuality, it.nearMe) }
                .distinctUntilChanged()
                .debounce(350)
                .collectLatest { key ->
                    if (key.tab == ExploreTab.Stations) runSearch(reset = true) else loadCatalog(key.tab)
                }
        }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }
    fun setTab(t: ExploreTab) = _state.update { it.copy(tab = t) }
    fun toggleOnlyWorking() = _state.update { it.copy(onlyWorking = !it.onlyWorking) }
    fun toggleHighQuality() = _state.update { it.copy(highQuality = !it.highQuality) }
    fun toggleNearMe() = _state.update { it.copy(nearMe = !it.nearMe) }

    fun loadMore() {
        viewModelScope.launch { runSearch(reset = false) }
    }

    fun retry() {
        viewModelScope.launch {
            if (_state.value.tab == ExploreTab.Stations) runSearch(reset = true) else loadCatalog(_state.value.tab)
        }
    }

    private suspend fun runSearch(reset: Boolean) {
        val s = _state.value
        val offset = if (reset) 0 else s.stations.size
        val text = s.query.trim().ifBlank { null }
        _state.update { it.copy(loading = true, error = false) }
        val base = StationQuery(
            name = text,
            countryCode = if (s.nearMe) deviceCountry() else null,
            hideBroken = s.onlyWorking,
            minBitrate = if (s.highQuality) 128 else null,
            limit = PAGE,
            offset = offset,
        )
        val result = runCatching {
            val byName = api.search(base)
            // Si no hay radios con ese nombre, probamos como género ("salsa", "jazz"...)
            if (byName.isEmpty() && reset && text != null) api.search(base.copy(name = null, tag = text.lowercase())) else byName
        }
        _state.update { cur ->
            result.fold(
                onSuccess = { list ->
                    cur.copy(
                        stations = if (reset) list else (cur.stations + list).distinctBy { it.id },
                        loading = false,
                        canLoadMore = list.size >= PAGE,
                    )
                },
                onFailure = { cur.copy(loading = false, error = true) },
            )
        }
    }

    private suspend fun loadCatalog(tab: ExploreTab) {
        val s = _state.value
        val needed = when (tab) {
            ExploreTab.Countries -> s.countries.isEmpty()
            ExploreTab.Genres -> s.tags.isEmpty()
            ExploreTab.Languages -> s.languages.isEmpty()
            ExploreTab.Stations -> false
        }
        if (!needed) return
        _state.update { it.copy(loading = true, error = false) }
        runCatching {
            when (tab) {
                ExploreTab.Countries -> {
                    val list = api.countries()
                    _state.update { it.copy(countries = list) }
                }
                ExploreTab.Genres -> {
                    val list = api.tags()
                    _state.update { it.copy(tags = list) }
                }
                ExploreTab.Languages -> {
                    val list = api.languages()
                    _state.update { it.copy(languages = list) }
                }
                ExploreTab.Stations -> Unit
            }
        }.onFailure { _state.update { it.copy(error = true) } }
        _state.update { it.copy(loading = false) }
    }

    private companion object {
        const val PAGE = 50
    }
}

// ---------------------------------------------------------------- Lista de emisoras (país, género, idioma, lista propia)

class StationListViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    val kind: String = handle.get<String>("kind").orEmpty()
    val value: String = handle.get<String>("value").orEmpty()
    val title: String = handle.get<String>("title").orEmpty()

    private val antena = app as AntenaApp
    private val remote = MutableStateFlow<List<Station>>(emptyList())
    val loading = MutableStateFlow(kind != KIND_USER_LIST)
    val error = MutableStateFlow(false)

    val stations: StateFlow<List<Station>> =
        if (kind == KIND_USER_LIST) {
            antena.library.lists
                .map { lists -> lists.firstOrNull { it.id == value }?.stations.orEmpty() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
        } else {
            remote.asStateFlow()
        }

    init {
        if (kind != KIND_USER_LIST) load()
    }

    fun load() {
        viewModelScope.launch {
            loading.value = true
            error.value = false
            val q = when (kind) {
                "country" -> StationQuery(countryCode = value, limit = 200)
                "tag" -> StationQuery(tag = value, limit = 200)
                "language" -> StationQuery(language = value, limit = 200)
                else -> StationQuery(limit = 100)
            }
            runCatching { antena.api.search(q) }
                .onSuccess { remote.value = it }
                .onFailure { error.value = true }
            loading.value = false
        }
    }

    companion object {
        const val KIND_USER_LIST = "userlist"
    }
}

// ---------------------------------------------------------------- Podcasts

data class PodcastsState(
    val top: List<Podcast> = emptyList(),
    val topLoading: Boolean = true,
    val topError: Boolean = false,
    val query: String = "",
    val results: List<Podcast> = emptyList(),
    val searching: Boolean = false,
    val searchError: Boolean = false,
)

@OptIn(FlowPreview::class)
class PodcastsViewModel(app: Application) : AndroidViewModel(app) {
    private val api = (app as AntenaApp).podcasts
    private val _state = MutableStateFlow(PodcastsState())
    val state: StateFlow<PodcastsState> = _state.asStateFlow()

    init {
        loadTop()
        viewModelScope.launch {
            _state.map { it.query.trim() }
                .distinctUntilChanged()
                .debounce(450)
                .collectLatest { q ->
                    if (q.length < 2) {
                        _state.update { it.copy(results = emptyList(), searching = false, searchError = false) }
                        return@collectLatest
                    }
                    _state.update { it.copy(searching = true, searchError = false) }
                    val res = runCatching { api.search(q) }
                    _state.update { cur ->
                        res.fold(
                            onSuccess = { cur.copy(results = it, searching = false) },
                            onFailure = { cur.copy(searching = false, searchError = true) },
                        )
                    }
                }
        }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun loadTop() {
        viewModelScope.launch {
            _state.update { it.copy(topLoading = true, topError = false) }
            val res = runCatching { api.top() }
            _state.update { cur ->
                res.fold(
                    onSuccess = { cur.copy(top = it, topLoading = false) },
                    onFailure = { cur.copy(topLoading = false, topError = true) },
                )
            }
        }
    }
}

class PodcastDetailViewModel(app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val antena = app as AntenaApp
    val id: Long = handle.get<String>("id")?.toLongOrNull() ?: 0L

    val podcast = MutableStateFlow<Podcast?>(antena.podcasts.cached(id))
    val description = MutableStateFlow("")
    val episodes = MutableStateFlow<List<Episode>>(emptyList())
    val loading = MutableStateFlow(true)
    val failed = MutableStateFlow(false)

    init {
        load()
    }

    fun load(force: Boolean = false) {
        viewModelScope.launch {
            loading.value = true
            failed.value = false
            runCatching {
                val p = podcast.value
                    ?: antena.library.followedPodcasts.first().firstOrNull { it.id == id }
                    ?: antena.podcasts.lookup(id)
                    ?: throw IllegalStateException("Podcast no encontrado")
                podcast.value = p
                antena.podcasts.remember(p)
                val feed = antena.podcasts.feed(p, forceRefresh = force)
                description.value = feed.description
                episodes.value = feed.episodes
            }.onFailure { failed.value = true }
            loading.value = false
        }
    }
}
