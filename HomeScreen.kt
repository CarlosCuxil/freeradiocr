package com.calin.antenamundo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.calin.antenamundo.data.countryName
import com.calin.antenamundo.ui.HomeViewModel
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.components.SpinningGlobe
import com.calin.antenamundo.ui.components.LoadingBox
import com.calin.antenamundo.ui.components.MessageBox
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.ui.components.SectionTitle
import com.calin.antenamundo.ui.components.StationCarousel
import com.calin.antenamundo.ui.openList
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Géneros rápidos: etiqueta que se muestra → etiqueta del catálogo. */
val QUICK_GENRES = listOf(
    "Noticias" to "news",
    "Pop" to "pop",
    "Latina" to "latin",
    "Rock" to "rock",
    "Jazz" to "jazz",
    "Lo-fi" to "lofi",
    "Clásica" to "classical",
    "Cristiana" to "christian",
    "Deportes" to "sports",
    "Salsa" to "salsa",
    "Reggaetón" to "reggaeton",
    "Electrónica" to "electronic",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    nav: NavController,
    player: PlayerViewModel,
    lib: LibraryViewModel,
    vm: HomeViewModel = viewModel(),
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val recents by lib.recents.collectAsStateWithLifecycle()
    val settings by lib.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var travelling by remember { mutableStateOf(false) }

    val surprise: () -> Unit = {
        if (!travelling) {
            travelling = true
            scope.launch {
                val s = vm.surprise()
                travelling = false
                if (s != null) {
                    player.play(s)
                    nav.navigate("player")
                }
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AntenaMark()
                Spacer(Modifier.width(10.dp))
                Text("antena·mundo", style = display(18, FontWeight.Bold), modifier = Modifier.weight(1f))
                RoundIconButton(Icons.Rounded.Search, "Buscar", onClick = { nav.navigate("explore") }, size = 44.dp)
                Spacer(Modifier.width(8.dp))
                RoundIconButton(Icons.Rounded.Tune, "Ajustes", onClick = { nav.navigate("settings") }, size = 44.dp)
                if (settings.userName.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(AM.Cyan),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(initialsOf(settings.userName), style = display(13, FontWeight.Bold, AM.Night))
                    }
                }
            }
        }

        item {
            val name = settings.userName.trim().split(" ").firstOrNull().orEmpty()
            Text(
                greeting() + if (name.isNotBlank()) ", $name" else "",
                style = body(14, color = AM.Muted),
                modifier = Modifier.padding(start = 20.dp, top = 14.dp),
            )
        }

        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .height(200.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(AM.Deep)
                    .border(1.dp, AM.Line, RoundedCornerShape(26.dp))
                    .clickable(role = Role.Button, onClickLabel = "Abrir el globo") {
                        nav.navigate("world") {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
            ) {
                SpinningGlobe(
                    points = ui.geo,
                    modifier = Modifier
                        .size(250.dp)
                        .align(Alignment.CenterEnd)
                        .offset(x = 80.dp),
                )
                Column(
                    Modifier
                        .padding(20.dp)
                        .width(190.dp)
                ) {
                    Text("Viaja a una radio de otro país", style = display(18))
                    Spacer(Modifier.height(6.dp))
                    Text("Toca el globo para moverlo o prueba suerte.", style = body(12, color = AM.Muted))
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(AM.Cyan)
                            .clickable(role = Role.Button, onClick = surprise)
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (travelling) {
                            CircularProgressIndicator(color = AM.Night, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = AM.Night, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Viaje sorpresa", style = body(14, FontWeight.SemiBold, AM.Night))
                    }
                }
            }
        }

        if (recents.isNotEmpty()) {
            item { SectionTitle("Seguir escuchando", "Historial") { nav.navigate("library") } }
            item { StationCarousel(recents.take(15)) { s -> player.play(s, recents) } }
        }

        item { SectionTitle("Populares en ${countryName(ui.country)}", "Ver todas") { nav.openList("country", ui.country, countryName(ui.country)) } }
        item {
            when {
                ui.loading && ui.local.isEmpty() -> LoadingBox()
                ui.local.isEmpty() -> MessageBox("No encontramos radios de tu país todavía.")
                else -> StationCarousel(ui.local) { s -> player.play(s, ui.local) }
            }
        }

        item { SectionTitle("Lo más escuchado del mundo") }
        item {
            when {
                ui.loading && ui.world.isEmpty() -> LoadingBox()
                else -> StationCarousel(ui.world) { s -> player.play(s, ui.world) }
            }
        }

        if (ui.error) {
            item { MessageBox("No hay conexión con el catálogo de radios.", "Reintentar", vm::load) }
        }

        item { SectionTitle("Géneros") }
        item {
            FlowRow(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUICK_GENRES.forEach { (label, tag) ->
                    Pill(label, selected = false, onClick = { nav.openList("tag", tag, label) })
                }
            }
        }
    }
}

@Composable
fun AntenaMark(size: androidx.compose.ui.unit.Dp = 30.dp) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val w = this.size.width
        val stroke = w * 0.075f
        drawOval(
            color = AM.Line2,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.08f, w * 0.48f),
            size = androidx.compose.ui.geometry.Size(w * 0.84f, w * 0.3f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * 0.8f),
        )
        drawLine(AM.Text, androidx.compose.ui.geometry.Offset(w / 2, w * 0.82f), androidx.compose.ui.geometry.Offset(w / 2, w * 0.36f), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawArc(
            color = AM.Cyan,
            startAngle = 210f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.28f, w * 0.18f),
            size = androidx.compose.ui.geometry.Size(w * 0.44f, w * 0.44f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
        drawArc(
            color = AM.Cyan.copy(alpha = 0.55f),
            startAngle = 215f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.12f, w * 0.04f),
            size = androidx.compose.ui.geometry.Size(w * 0.76f, w * 0.76f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke * 0.9f, cap = androidx.compose.ui.graphics.StrokeCap.Round),
        )
        drawCircle(AM.Cyan, radius = w * 0.08f, center = androidx.compose.ui.geometry.Offset(w / 2, w * 0.36f))
    }
}

private fun greeting(): String {
    val h = LocalTime.now().hour
    return when {
        h < 12 -> "Buenos días"
        h < 19 -> "Buenas tardes"
        else -> "Buenas noches"
    }
}

fun initialsOf(name: String): String =
    name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
