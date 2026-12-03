package com.calin.antenamundo.ui.components

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import com.calin.antenamundo.ui.theme.AM
import kotlinx.coroutines.delay
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Coordenadas de Ciudad de Guatemala. */
val HOME_POINT = 14.63 to -90.51

// ------------------------------------------------------------------ Datos

/**
 * Contornos de los continentes (Natural Earth, dominio público), ~5.400 puntos.
 * Se guardan senos y cosenos ya calculados para que cada cuadro sea muy barato.
 */
class LandShapes(
    val starts: IntArray,
    val sinLat: FloatArray,
    val cosLat: FloatArray,
    val sinLon: FloatArray,
    val cosLon: FloatArray,
)

object LandData {
    @Volatile
    private var cached: LandShapes? = null

    fun get(context: Context): LandShapes =
        cached ?: synchronized(this) { cached ?: read(context).also { cached = it } }

    private fun read(context: Context): LandShapes {
        val bytes = context.assets.open("land.bin").use { it.readBytes() }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val polygons = buf.int
        val starts = IntArray(polygons + 1)
        val lat = ArrayList<Float>(6000)
        val lon = ArrayList<Float>(6000)
        for (p in 0 until polygons) {
            starts[p] = lat.size
            val n = buf.int
            repeat(n) {
                lon += buf.short / 100f
                lat += buf.short / 100f
            }
        }
        starts[polygons] = lat.size
        val size = lat.size
        return LandShapes(
            starts = starts,
            sinLat = FloatArray(size) { sin(Math.toRadians(lat[it].toDouble())).toFloat() },
            cosLat = FloatArray(size) { cos(Math.toRadians(lat[it].toDouble())).toFloat() },
            sinLon = FloatArray(size) { sin(Math.toRadians(lon[it].toDouble())).toFloat() },
            cosLon = FloatArray(size) { cos(Math.toRadians(lon[it].toDouble())).toFloat() },
        )
    }
}

/** Puntos (emisoras) con sus senos/cosenos ya calculados. */
class GlobePoints(lats: DoubleArray, lons: DoubleArray) {
    val size = lats.size
    val sinLat = FloatArray(size) { sin(Math.toRadians(lats[it])).toFloat() }
    val cosLat = FloatArray(size) { cos(Math.toRadians(lats[it])).toFloat() }
    val sinLon = FloatArray(size) { sin(Math.toRadians(lons[it])).toFloat() }
    val cosLon = FloatArray(size) { cos(Math.toRadians(lons[it])).toFloat() }

    companion object {
        fun of(points: List<Pair<Double, Double>>) = GlobePoints(
            DoubleArray(points.size) { points[it].first },
            DoubleArray(points.size) { points[it].second },
        )
    }
}

/** Vista de la cámara: latitud/longitud del centro (grados) y zoom. */
data class GlobeView(val lat: Float, val lon: Float, val zoom: Float)

// ------------------------------------------------------------------ Dibujo

private val OceanLight = Color(0xFF1A3A6E)
private val OceanMid = Color(0xFF0B1B42)
private val OceanDark = Color(0xFF040A1C)
private val Land = Color(0xFF24476B)
private val Coast = Color(0xFF5B83B3)
private val CityLight = Color(0xFFFFD27A)

/**
 * Dibuja el globo con proyección ortográfica: océano con luz, continentes, brillo de
 * atmósfera y las emisoras como luces de ciudad. [selected] = índice resaltado en cian.
 */
fun DrawScope.drawGlobe(
    land: LandShapes,
    dots: GlobePoints?,
    view: GlobeView,
    path: Path,
    baseRadius: Float,
    selected: Int = -1,
    home: Pair<Double, Double>? = null,
) {
    val r = baseRadius * view.zoom
    val c = center
    val lat0 = Math.toRadians(view.lat.toDouble())
    val lon0 = Math.toRadians(view.lon.toDouble())
    val sLat0 = sin(lat0).toFloat()
    val cLat0 = cos(lat0).toFloat()
    val sLon0 = sin(lon0).toFloat()
    val cLon0 = cos(lon0).toFloat()

    // Atmósfera
    drawCircle(AM.Cyan.copy(alpha = 0.05f), radius = r + 14f, center = c, style = Stroke(16f))
    drawCircle(AM.Cyan.copy(alpha = 0.10f), radius = r + 6f, center = c, style = Stroke(8f))
    drawCircle(AM.Cyan.copy(alpha = 0.30f), radius = r + 1f, center = c, style = Stroke(2f))

    // Océano con luz desde arriba a la izquierda
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(OceanLight, OceanMid, OceanDark),
            center = Offset(c.x - r * 0.35f, c.y - r * 0.4f),
            radius = r * 1.45f,
        ),
        radius = r,
        center = c,
    )

    // Continentes
    path.reset()
    for (p in 0 until land.starts.size - 1) {
        val from = land.starts[p]
        val to = land.starts[p + 1]
        var anyVisible = false
        for (i in from until to) {
            val cosDLon = land.cosLon[i] * cLon0 + land.sinLon[i] * sLon0
            if (sLat0 * land.sinLat[i] + cLat0 * land.cosLat[i] * cosDLon >= 0f) {
                anyVisible = true
                break
            }
        }
        if (!anyVisible) continue
        for (i in from until to) {
            val cosDLon = land.cosLon[i] * cLon0 + land.sinLon[i] * sLon0
            val sinDLon = land.sinLon[i] * cLon0 - land.cosLon[i] * sLon0
            var x = r * land.cosLat[i] * sinDLon
            var y = r * (cLat0 * land.sinLat[i] - sLat0 * land.cosLat[i] * cosDLon)
            val visible = sLat0 * land.sinLat[i] + cLat0 * land.cosLat[i] * cosDLon >= 0f
            if (!visible) {
                // Los puntos del otro lado se pegan al borde: recorta el continente en el horizonte
                val d = sqrt(x * x + y * y)
                if (d > 0f) {
                    x = x / d * r
                    y = y / d * r
                }
            }
            val px = c.x + x
            val py = c.y - y
            if (i == from) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
    }
    drawPath(path, Land)
    drawPath(path, Coast.copy(alpha = 0.7f), style = Stroke(width = 1.3f))

    // Sombra en el borde (da volumen) y reflejo suave
    drawCircle(
        brush = Brush.radialGradient(
            0.55f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.55f),
            center = c,
            radius = r,
        ),
        radius = r,
        center = c,
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(c.x - r * 0.4f, c.y - r * 0.45f),
            radius = r * 0.7f,
        ),
        radius = r,
        center = c,
    )

    // Emisoras como luces de ciudad
    if (dots != null) {
        val dotR = (1.4f + view.zoom * 0.45f) * density
        val glow = view.zoom >= 2f
        for (i in 0 until dots.size) {
            val cosDLon = dots.cosLon[i] * cLon0 + dots.sinLon[i] * sLon0
            val vis = sLat0 * dots.sinLat[i] + cLat0 * dots.cosLat[i] * cosDLon
            if (vis < 0f) continue
            val sinDLon = dots.sinLon[i] * cLon0 - dots.cosLon[i] * sLon0
            val px = c.x + r * dots.cosLat[i] * sinDLon
            val py = c.y - r * (cLat0 * dots.sinLat[i] - sLat0 * dots.cosLat[i] * cosDLon)
            if (px < -10f || py < -10f || px > size.width + 10f || py > size.height + 10f) continue
            val alpha = 0.35f + 0.65f * vis
            if (glow) drawCircle(CityLight.copy(alpha = 0.18f * alpha), dotR * 2.6f, Offset(px, py))
            drawCircle(CityLight.copy(alpha = alpha), dotR, Offset(px, py))
        }
        if (selected in 0 until dots.size) {
            val i = selected
            val cosDLon = dots.cosLon[i] * cLon0 + dots.sinLon[i] * sLon0
            if (sLat0 * dots.sinLat[i] + cLat0 * dots.cosLat[i] * cosDLon >= 0f) {
                val sinDLon = dots.sinLon[i] * cLon0 - dots.cosLon[i] * sLon0
                val p = Offset(
                    c.x + r * dots.cosLat[i] * sinDLon,
                    c.y - r * (cLat0 * dots.sinLat[i] - sLat0 * dots.cosLat[i] * cosDLon),
                )
                drawCircle(AM.Cyan.copy(alpha = 0.25f), dotR * 5f, p)
                drawCircle(AM.Cyan, dotR * 2f, p)
            }
        }
    }

    // Tu ciudad
    if (home != null) {
        val phi = Math.toRadians(home.first)
        val lam = Math.toRadians(home.second) - lon0
        val vis = sin(lat0) * sin(phi) + cos(lat0) * cos(phi) * cos(lam)
        if (vis >= 0) {
            val p = Offset(
                c.x + (r * cos(phi) * sin(lam)).toFloat(),
                c.y - (r * (cos(lat0) * sin(phi) - sin(lat0) * cos(phi) * cos(lam))).toFloat(),
            )
            drawCircle(AM.Cyan.copy(alpha = 0.22f), 10f * density, p)
            drawCircle(AM.Cyan, 4f * density, p)
        }
    }
}

/**
 * Globo decorativo (Inicio): gira despacio a ~20 cuadros por segundo para no gastar batería.
 */
@Composable
fun SpinningGlobe(
    points: List<Pair<Double, Double>>,
    modifier: Modifier = Modifier,
    startLat: Float = 14f,
    startLon: Float = -90f,
) {
    val context = LocalContext.current
    val land = remember { LandData.get(context) }
    val dots = remember(points) { if (points.isEmpty()) null else GlobePoints.of(points) }
    val path = remember { Path() }
    var lon by remember { mutableFloatStateOf(startLon) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(50)
            lon += 0.25f
        }
    }
    Canvas(modifier) {
        drawGlobe(
            land = land,
            dots = dots,
            view = GlobeView(startLat, lon, 1f),
            path = path,
            baseRadius = size.minDimension / 2f - 8f * density,
            home = HOME_POINT,
        )
    }
}
