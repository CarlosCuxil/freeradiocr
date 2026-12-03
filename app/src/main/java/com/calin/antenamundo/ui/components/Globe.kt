package com.calin.antenamundo.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import com.calin.antenamundo.ui.theme.AM
import kotlin.math.cos
import kotlin.math.sin

/** Coordenadas de Ciudad de Guatemala: el punto que brilla. */
val HOME_POINT = 14.63 to -90.51

/**
 * Globo terráqueo que gira despacio. Cada punto es una emisora real del catálogo
 * (las que tienen ubicación), dibujada con proyección ortográfica.
 */
@Composable
fun Globe(
    points: List<Pair<Double, Double>>,
    modifier: Modifier = Modifier,
    highlight: Pair<Double, Double>? = HOME_POINT,
) {
    val transition = rememberInfiniteTransition(label = "globe")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 120_000, easing = LinearEasing)),
        label = "rotation",
    )

    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val c = center
        // Empieza mirando a América y gira hacia el este
        val lon0 = Math.toRadians(-90.0 + 30.0 - rotation)
        val lat0 = Math.toRadians(14.0)
        val sinLat0 = sin(lat0)
        val cosLat0 = cos(lat0)

        fun project(lat: Double, lon: Double): Offset? {
            val phi = Math.toRadians(lat)
            val lam = Math.toRadians(lon) - lon0
            val visible = sinLat0 * sin(phi) + cosLat0 * cos(phi) * cos(lam)
            if (visible < 0) return null
            val x = radius * cos(phi) * sin(lam)
            val y = radius * (cosLat0 * sin(phi) - sinLat0 * cos(phi) * cos(lam))
            return Offset(c.x + x.toFloat(), c.y - y.toFloat())
        }

        drawCircle(color = AM.Deep, radius = radius, center = c)
        drawCircle(color = AM.Cyan.copy(alpha = 0.10f), radius = radius + 6f, center = c, style = Stroke(width = 10f))
        drawCircle(color = AM.Line2, radius = radius, center = c, style = Stroke(width = 1.5f))

        // Paralelos y meridianos
        for (lat in -60..60 step 30) {
            var prev: Offset? = null
            for (lon in -180..180 step 4) {
                val p = project(lat.toDouble(), lon.toDouble())
                if (p != null && prev != null) drawLine(AM.Grid, prev, p, strokeWidth = 1.2f)
                prev = p
            }
        }
        for (lon in -180 until 180 step 30) {
            var prev: Offset? = null
            for (lat in -90..90 step 4) {
                val p = project(lat.toDouble(), lon.toDouble())
                if (p != null && prev != null) drawLine(AM.Grid, prev, p, strokeWidth = 1.2f)
                prev = p
            }
        }

        // Emisoras
        val dot = radius * 0.012f + 1.2f
        for ((lat, lon) in points) {
            val p = project(lat, lon) ?: continue
            drawCircle(color = AM.Dot, radius = dot, center = p)
        }

        // Tu ciudad
        highlight?.let { (lat, lon) ->
            project(lat, lon)?.let { p ->
                drawCircle(color = AM.Cyan.copy(alpha = 0.18f), radius = dot * 6f, center = p)
                drawCircle(color = AM.Cyan, radius = dot * 2.4f, center = p)
            }
        }
    }
}
