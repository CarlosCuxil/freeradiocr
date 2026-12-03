package com.calin.antenamundo.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.calin.antenamundo.data.Station
import com.calin.antenamundo.playback.PlaybackStatus
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.ui.components.StationLogo
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(nav: NavController, player: PlayerViewModel, lib: LibraryViewModel) {
    val now by player.state.collectAsStateWithLifecycle()
    val favorites by lib.favorites.collectAsStateWithLifecycle()
    val lists by lib.lists.collectAsStateWithLifecycle()
    val sleepEndsAt by PlaybackStatus.sleepEndsAt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showLists by remember { mutableStateOf(false) }

    val station = now.station
    if (station == null && now.episode != null) {
        var epTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(sleepEndsAt) {
            while (sleepEndsAt > 0) {
                epTick = System.currentTimeMillis()
                delay(1_000)
            }
        }
        EpisodePlayer(
            nav = nav,
            player = player,
            now = now,
            sleepLabel = if (sleepEndsAt > 0) formatRemaining(sleepEndsAt - epTick) else "Dormir",
            sleepActive = sleepEndsAt > 0,
        )
        return
    }
    if (station == null) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Todavía no suena nada", style = display(18))
            Spacer(Modifier.height(12.dp))
            Pill("Explorar radios", selected = true, onClick = { nav.navigate("explore") })
        }
        return
    }
    val isFavorite = favorites.any { it.id == station.id }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Rounded.KeyboardArrowDown, "Minimizar", onClick = { nav.popBackStack() }, size = 44.dp)
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (now.hasError) AM.Pink else AM.Cyan)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when {
                        now.hasError -> "Reconectando…"
                        now.isBuffering -> "Conectando…"
                        else -> "En vivo" + if (station.countryCode.isNotBlank()) " · ${station.countryCode}" else ""
                    },
                    style = body(12, color = AM.Muted),
                )
            }
            RoundIconButton(Icons.Rounded.Share, "Compartir", onClick = { shareStation(context, station) }, size = 44.dp)
        }

        // Logo dentro de las "ondas"
        Box(
            Modifier
                .padding(top = 18.dp)
                .fillMaxWidth(0.82f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().border(1.dp, AM.Grid, CircleShape))
            Box(Modifier.fillMaxSize(0.82f).border(1.dp, AM.Line2, CircleShape))
            Box(Modifier.fillMaxSize(0.64f).border(2.dp, AM.Cyan.copy(alpha = if (now.isPlaying) 0.45f else 0.15f), CircleShape))
            StationLogo(station, 150.dp, corner = 40.dp)
            if (now.isBuffering) {
                CircularProgressIndicator(color = AM.Cyan, strokeWidth = 3.dp, modifier = Modifier.size(190.dp))
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            station.displayName,
            style = display(26, FontWeight.Bold),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val sub = listOf(station.place, station.tagList.take(3).joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · ")
        if (sub.isNotBlank()) {
            Text(sub, style = body(13, color = AM.Muted), textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
        }

        // Qué suena ahora (cuando la emisora lo envía) o datos del stream
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(AM.Card)
                .border(1.dp, AM.Line, RoundedCornerShape(18.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AM.Grid),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = AM.Cyan)
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(if (now.song != null) "Ahora suena" else "Transmisión", style = body(11, color = AM.Muted))
                Text(
                    now.song ?: station.quality.ifBlank { "En vivo" },
                    style = body(14, FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val song = now.song
            if (song != null) {
                Pill("Buscarla", selected = false, onClick = {
                    val uri = Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(song))
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                })
            }
        }

        if (now.hasError) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, AM.Pink.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Esta emisora no responde. Lo seguimos intentando.", style = body(12, color = AM.Text), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Pill("Reintentar", selected = true, onClick = player::retry)
            }
        }

        // Controles
        Row(
            Modifier.padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.Rounded.SkipPrevious, "Emisora anterior", onClick = player::previous, size = 58.dp, enabled = now.hasPrevious)
            RoundIconButton(
                if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (now.isPlaying) "Pausar" else "Reproducir",
                onClick = player::togglePlay,
                size = 82.dp,
                background = AM.Text,
                tint = AM.Night,
            )
            RoundIconButton(Icons.Rounded.SkipNext, "Emisora siguiente", onClick = player::next, size = 58.dp, enabled = now.hasNext)
        }

        // Acciones
        var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(sleepEndsAt) {
            while (sleepEndsAt > 0) {
                tick = System.currentTimeMillis()
                delay(1_000)
            }
        }
        val sleepLabel = if (sleepEndsAt > 0) formatRemaining(sleepEndsAt - tick) else "Dormir"

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 26.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(AM.Card)
                .border(1.dp, AM.Line, RoundedCornerShape(20.dp))
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            ActionItem(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (isFavorite) "Guardada" else "Guardar",
                if (isFavorite) AM.Cyan else AM.Text,
            ) { lib.toggleFavorite(station) }
            ActionItem(Icons.Rounded.Bedtime, sleepLabel, if (sleepEndsAt > 0) AM.Cyan else AM.Text) { nav.navigate("sleep") }
            ActionItem(Icons.Rounded.Equalizer, "Sonido") { nav.navigate("settings") }
            ActionItem(Icons.AutoMirrored.Rounded.PlaylistAdd, "A una lista") { showLists = true }
            if (station.homepage.isNotBlank()) {
                ActionItem(Icons.AutoMirrored.Rounded.OpenInNew, "Web") {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(station.homepage))) }
                }
            }
        }
        Text(
            "Sigue sonando con la pantalla apagada y en Android Auto",
            style = body(11, color = AM.Muted),
            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
        )
    }

    if (showLists) {
        AddToListDialog(
            station = station,
            listNames = lists.map { it.id to it.name },
            onPick = { id ->
                lib.addToList(id, station)
                showLists = false
            },
            onCreate = { name ->
                lib.createList(name, station)
                showLists = false
            },
            onDismiss = { showLists = false },
        )
    }
}

@Composable
private fun ActionItem(icon: ImageVector, label: String, tint: Color = AM.Text, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = body(10, color = tint), maxLines = 1)
    }
}

@Composable
private fun AddToListDialog(
    station: Station,
    listNames: List<Pair<String, String>>,
    onPick: (String) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AM.Card,
        title = { Text("Agregar ${station.displayName}", style = display(16)) },
        text = {
            Column {
                if (listNames.isNotEmpty()) {
                    LazyColumn(Modifier.height((listNames.size.coerceAtMost(5) * 48).dp)) {
                        items(listNames, key = { it.first }) { (id, name) ->
                            Text(
                                name,
                                style = body(15),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPick(id) }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("Nueva lista (ej. Para el carro)") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AM.Cyan,
                        unfocusedBorderColor = AM.Line,
                        cursorColor = AM.Cyan,
                        focusedLabelColor = AM.Cyan,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(newName) }, enabled = newName.isNotBlank()) { Text("Crear y agregar", color = AM.Cyan) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar", color = AM.Muted) }
        },
    )
}

private fun shareStation(context: android.content.Context, station: Station) {
    val text = buildString {
        append("Estoy escuchando ${station.displayName}")
        if (station.place.isNotBlank()) append(" (${station.place})")
        append(" en Antena Mundo")
        if (station.homepage.isNotBlank()) append("\n${station.homepage}")
    }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, "Compartir radio")) }
}

fun formatRemaining(ms: Long): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return if (m >= 60) "%d:%02d:%02d".format(m / 60, m % 60, s) else "%d:%02d".format(m, s)
}
