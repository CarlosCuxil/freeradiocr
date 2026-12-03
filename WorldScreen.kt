package com.calin.antenamundo.ui.screens

import android.app.Application
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.calin.antenamundo.AntenaApp
import com.calin.antenamundo.data.GeoStations
import com.calin.antenamundo.data.Station
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.components.GlobePoints
import com.calin.antenamundo.ui.components.GlobeView
import com.calin.antenamundo.ui.components.HOME_POINT
import com.calin.antenamundo.ui.components.LandData
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.ui.components.StationLogo
import com.calin.antenamundo.ui.components.drawGlobe
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val MIN_ZOOM = 0.9f
private const val MAX_ZOOM = 9f

class WorldViewModel(app: Application) : AndroidViewModel(app) {
    private val antena = app as AntenaApp
    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations.asStateFlow()
    val loading = MutableStateFlow(true)

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            loading.value = true
            _stations.value = GeoStations.load(antena, antena.api)
            loading.value = false
        }
    }
}

/** Emisoras con sus vectores 3D para encontrar rápido la más cercana al centro. */
private class StationIndex(val stations: List<Station>) {
    val points = GlobePoints(
        DoubleArray(stations.size) { stations[it].geoLat ?: 0.0 },
        DoubleArray(stations.size) { stations[it].geoLong ?: 0.0 },
    )
    private val vx = FloatArray(stations.size) { points.cosLat[it] * points.cosLon[it] }
    private val vy = FloatArray(stations.size) { points.cosLat[it] * points.sinLon[it] }
    private val vz = FloatArray(stations.size) { points.sinLat[it] }

    /** Índice de la emisora más cercana al centro de la vista, o -1 si no hay ninguna cerca. */
    fun nearest(latDeg: Float, lonDeg: Float, maxAngleDeg: Float): Int {
        val lat = Math.toRadians(latDeg.toDouble())
        val lon = Math.toRadians(lonDeg.toDouble())
        val cx = (cos(lat) * cos(lon)).toFloat()
        val cy = (cos(lat) * sin(lon)).toFloat()
        val cz = sin(lat).toFloat()
        val minDot = cos(Math.toRadians(maxAngleDeg.toDouble())).toFloat()
        var best = -1
        var bestDot = minDot
        for (i in stations.indices) {
            val d = vx[i] * cx + vy[i] * cy + vz[i] * cz
            if (d > bestDot) {
                bestDot = d
                best = i
            }
        }
        return best
    }

    /** Emisoras de la misma ciudad que [index]. */
    fun sameCity(index: Int): List<Station> {
        val s = stations[index]
        val lat = s.geoLat ?: return listOf(s)
        val lon = s.geoLong ?: return listOf(s)
        return stations.filter {
            val la = it.geoLat
            val lo = it.geoLong
            la != null && lo != null && abs(la - lat) < 0.3 && abs(lo - lon) < 0.3
        }.sortedByDescending { it.clickCount }
    }
}

/**
 * Pestaña Mundo: el globo se arrastra con el dedo, se acerca con dos dedos y,
 * al detenerse sobre una ciudad, sintoniza su radio (como radio.garden).
 */
@Composable
fun WorldScreen(
    nav: NavController,
    player: PlayerViewModel,
    lib: LibraryViewModel,
    vm: WorldViewModel = viewModel(),
) {
    val context = LocalContext.current
    val stations by vm.stations.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val settings by lib.settings.collectAsStateWithLifecycle()
    val favorites by lib.favorites.collectAsStateWithLifecycle()
    val now by player.state.collectAsStateWithLifecycle()

    val land = remember { LandData.get(context) }
    val index = remember(stations) { if (stations.isEmpty()) null else StationIndex(stations) }
    val path = remember { Path() }
    val scope = rememberCoroutineScope()

    var lat by remember { mutableFloatStateOf(HOME_POINT.first.toFloat()) }
    var lon by remember { mutableFloatStateOf(HOME_POINT.second.toFloat()) }
    var zoom by remember { mutableFloatStateOf(1.6f) }
    var interacted by remember { mutableStateOf(false) }
    var motion by remember { mutableStateOf<Job?>(null) }
    var cityPick by remember { mutableIntStateOf(0) }

    val hovered by remember(index) {
        derivedStateOf { index?.nearest(lat, lon, 5f / zoom) ?: -1 }
    }
    val city = remember(index, hovered) {
        if (index != null && hovered >= 0) index.sameCity(hovered) else emptyList()
    }
    val current: Station? = city.getOrNull(cityPick.coerceIn(0, (city.size - 1).coerceAtLeast(0)))

    LaunchedEffect(hovered) { cityPick = 0 }

    // Sintoniza cuando el globo se detiene sobre una ciudad
    LaunchedEffect(current?.id, settings.tuneOnMove, interacted) {
        val s = current ?: return@LaunchedEffect
        if (!interacted || !settings.tuneOnMove || now.station?.id == s.id) return@LaunchedEffect
        delay(850)
        player.play(s, city)
    }

    fun flyTo(targetLat: Float, targetLon: Float, targetZoom: Float = zoom.coerceAtLeast(2.2f), then: () -> Unit = {}) {
        motion?.cancel()
        motion = scope.launch {
            val startLat = lat
            val startLon = lon
            val startZoom = zoom
            var dLon = targetLon - startLon
            while (dLon > 180f) dLon -= 360f
            while (dLon < -180f) dLon += 360f
            val start = withFrameNanos { it }
            var t = 0f
            while (t < 1f) {
                val nowNs = withFrameNanos { it }
                t = ((nowNs - start) / 1_200_000_000f).coerceAtMost(1f)
                val e = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f
                lat = startLat + (targetLat - startLat) * e
                lon = startLon + dLon * e
                zoom = startZoom + (targetZoom - startZoom) * e
            }
            then()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        motion?.cancel()
                        interacted = true
                        val tracker = VelocityTracker()
                        var pinched = false
                        val base = size.width.coerceAtMost(size.height) * 0.42f
                        do {
                            val event = awaitPointerEvent()
                            val zoomChange = event.calculateZoom()
                            val pan = event.calculatePan()
                            if (zoomChange != 1f) {
                                pinched = true
                                zoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            }
                            if (pan != Offset.Zero) {
                                val r = base * zoom
                                lon -= Math.toDegrees((pan.x / r).toDouble()).toFloat()
                                lat = (lat + Math.toDegrees((pan.y / r).toDouble()).toFloat()).coerceIn(-80f, 80f)
                            }
                            event.changes.firstOrNull()?.let { tracker.addPosition(it.uptimeMillis, it.position) }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (event.changes.any { it.pressed })

                        if (!pinched) {
                            val v = tracker.calculateVelocity()
                            val r = base * zoom
                            var vLon = -Math.toDegrees((v.x / r).toDouble()).toFloat()
                            var vLat = Math.toDegrees((v.y / r).toDouble()).toFloat()
                            motion = scope.launch {
                                var last = withFrameNanos { it }
                                while (abs(vLon) + abs(vLat) > 0.8f) {
                                    val t = withFrameNanos { it }
                                    val dt = (t - last) / 1_000_000_000f
                                    last = t
                                    lon += vLon * dt
                                    lat = (lat + vLat * dt).coerceIn(-80f, 80f)
                                    val friction = exp(-3.5f * dt)
                                    vLon *= friction
                                    vLat *= friction
                                }
                            }
                        }
                    }
                }
        ) {
            drawGlobe(
                land = land,
                dots = index?.points,
                view = GlobeView(lat, lon, zoom),
                path = path,
                baseRadius = size.minDimension * 0.42f,
                selected = hovered,
            )
            // Mira en el centro
            drawCircle(AM.Text.copy(alpha = 0.55f), radius = 18.dp.toPx(), center = center, style = Stroke(1.5.dp.toPx()))
            drawCircle(AM.Text.copy(alpha = 0.8f), radius = 2.dp.toPx(), center = center)
        }

        // Barra superior: buscar, viaje sorpresa, sintonizar al mover
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.Rounded.Search, "Buscar", onClick = { nav.navigate("explore") }, size = 44.dp)
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(AM.Cyan)
                    .clickable(role = Role.Button) {
                        val list = stations
                        if (list.isEmpty()) return@clickable
                        val pick = list.filter { it.favicon.isNotBlank() }.ifEmpty { list }.random()
                        interacted = false
                        flyTo(pick.geoLat?.toFloat() ?: lat, pick.geoLong?.toFloat() ?: lon, 3f) {
                            player.play(pick)
                            interacted = true
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = AM.Night, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Viaje sorpresa", style = body(13, FontWeight.SemiBold, AM.Night))
            }
            Spacer(Modifier.weight(1f))
            Pill(
                if (settings.tuneOnMove) "Auto: sí" else "Auto: no",
                selected = settings.tuneOnMove,
                onClick = { lib.updateSettings { it.copy(tuneOnMove = !it.tuneOnMove) } },
            )
        }

        // Zoom y volver a casa
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RoundIconButton(Icons.Rounded.Add, "Acercar", onClick = { flyTo(lat, lon, (zoom * 1.6f).coerceAtMost(MAX_ZOOM)) }, size = 40.dp)
            RoundIconButton(Icons.Rounded.Remove, "Alejar", onClick = { flyTo(lat, lon, (zoom / 1.6f).coerceAtLeast(MIN_ZOOM)) }, size = 40.dp)
            RoundIconButton(
                Icons.Rounded.MyLocation,
                "Ir a Guatemala",
                onClick = { flyTo(HOME_POINT.first.toFloat(), HOME_POINT.second.toFloat(), 3f) },
                size = 40.dp,
            )
        }

        // Tarjeta de la emisora bajo la mira
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            when {
                loading && stations.isEmpty() -> Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(AM.Card)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = AM.Cyan, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Cargando las radios del mundo…", style = body(13, color = AM.Muted))
                }

                current == null -> Text(
                    if (interacted) "Mueve el globo hasta una luz para sintonizar" else "Arrastra el globo · pellizca para acercar",
                    style = body(13, color = AM.Muted),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AM.Night.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )

                else -> {
                    val isPlaying = now.station?.id == current.id
                    val isFav = favorites.any { it.id == current.id }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(AM.Card)
                            .border(1.dp, if (isPlaying) AM.Cyan else AM.Line2, RoundedCornerShape(22.dp))
                            .clickable { if (isPlaying) nav.navigate("player") else player.play(current, city) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StationLogo(current, 52.dp)
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(current.displayName, style = body(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                current.place.ifBlank { current.country },
                                style = body(12, color = AM.Muted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (city.size > 1) {
                                Text("${cityPick + 1} de ${city.size} radios aquí", style = body(11, color = AM.Cyan))
                            }
                        }
                        if (city.size > 1) {
                            RoundIconButton(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                "Radio anterior de esta ciudad",
                                onClick = { cityPick = (cityPick - 1 + city.size) % city.size },
                                size = 36.dp,
                                background = AM.Deep,
                            )
                            Spacer(Modifier.width(4.dp))
                            RoundIconButton(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                "Siguiente radio de esta ciudad",
                                onClick = { cityPick = (cityPick + 1) % city.size },
                                size = 36.dp,
                                background = AM.Deep,
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        RoundIconButton(
                            if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            if (isFav) "Quitar de Mis ondas" else "Guardar en Mis ondas",
                            onClick = { lib.toggleFavorite(current) },
                            size = 36.dp,
                            background = AM.Deep,
                            tint = if (isFav) AM.Cyan else AM.Text,
                        )
                        if (!settings.tuneOnMove && !isPlaying) {
                            Spacer(Modifier.width(4.dp))
                            RoundIconButton(
                                Icons.Rounded.PlayArrow,
                                "Escuchar",
                                onClick = { player.play(current, city) },
                                size = 40.dp,
                                background = AM.Text,
                                tint = AM.Night,
                            )
                        }
                    }
                }
            }
        }
    }
}
