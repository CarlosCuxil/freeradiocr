@file:OptIn(ExperimentalTextApi::class)

package com.calin.antenamundo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.calin.antenamundo.R

/** Paleta "Ondas de noche". */
object AM {
    val Night = Color(0xFF070B18)
    val Deep = Color(0xFF0E1631)
    val Card = Color(0xFF111A33)
    val Raised = Color(0xFF16224A)
    val Line = Color(0xFF24304F)
    val Line2 = Color(0xFF2C3A60)
    val Grid = Color(0xFF1E2A4A)
    val Cyan = Color(0xFF4FE3D0)
    val Text = Color(0xFFEAF2FF)
    val Muted = Color(0xFF9FB0CF)
    val Pink = Color(0xFFFF7AB6)
    val Yellow = Color(0xFFFFC857)
    val Dot = Color(0xFF7F93C4)
}

val Unbounded = FontFamily(
    Font(R.font.unbounded, FontWeight.Light),
    Font(R.font.unbounded, FontWeight.Normal),
    Font(R.font.unbounded, FontWeight.Medium),
    Font(R.font.unbounded, FontWeight.Bold),
)

val Sora = FontFamily(
    Font(R.font.sora, FontWeight.Normal),
    Font(R.font.sora, FontWeight.Medium),
    Font(R.font.sora, FontWeight.SemiBold),
    Font(R.font.sora, FontWeight.Bold),
)

fun display(size: Int, weight: FontWeight = FontWeight.Medium, color: Color = AM.Text) =
    TextStyle(fontFamily = Unbounded, fontWeight = weight, fontSize = size.sp, color = color)

fun body(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = AM.Text) =
    TextStyle(fontFamily = Sora, fontWeight = weight, fontSize = size.sp, color = color)

private val base = Typography()

private val AntenaTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = Unbounded),
    displayMedium = base.displayMedium.copy(fontFamily = Unbounded),
    displaySmall = base.displaySmall.copy(fontFamily = Unbounded),
    headlineLarge = base.headlineLarge.copy(fontFamily = Unbounded),
    headlineMedium = base.headlineMedium.copy(fontFamily = Unbounded),
    headlineSmall = base.headlineSmall.copy(fontFamily = Unbounded),
    titleLarge = base.titleLarge.copy(fontFamily = Unbounded),
    titleMedium = base.titleMedium.copy(fontFamily = Sora),
    titleSmall = base.titleSmall.copy(fontFamily = Sora),
    bodyLarge = base.bodyLarge.copy(fontFamily = Sora),
    bodyMedium = base.bodyMedium.copy(fontFamily = Sora),
    bodySmall = base.bodySmall.copy(fontFamily = Sora),
    labelLarge = base.labelLarge.copy(fontFamily = Sora),
    labelMedium = base.labelMedium.copy(fontFamily = Sora),
    labelSmall = base.labelSmall.copy(fontFamily = Sora),
)

@Composable
fun AntenaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AM.Cyan,
            onPrimary = AM.Night,
            secondary = AM.Pink,
            onSecondary = AM.Night,
            background = AM.Night,
            onBackground = AM.Text,
            surface = AM.Card,
            onSurface = AM.Text,
            surfaceVariant = AM.Deep,
            onSurfaceVariant = AM.Muted,
            surfaceContainerHigh = AM.Card,
            outline = AM.Line,
        ),
        typography = AntenaTypography,
        content = content,
    )
}
