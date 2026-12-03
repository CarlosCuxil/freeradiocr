package com.calin.antenamundo.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.calin.antenamundo.ui.NowPlaying
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.components.Artwork
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display

/** Reproductor de episodios: barra de avance, saltos, velocidad y temporizador. */
@Composable
fun EpisodePlayer(nav: NavController, player: PlayerViewModel, now: NowPlaying, sleepLabel: String, sleepActive: Boolean) {
    val episode = now.episode ?: return
    val context = LocalContext.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = now.durationMs.takeIf { it > 0 } ?: (episode.durationSec * 1000)
    val fraction = if (duration > 0) (now.positionMs / duration.toFloat()).coerceIn(0f, 1f) else 0f
    val shown = dragging ?: fraction
    val shownMs = (shown * duration).toLong()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Rounded.KeyboardArrowDown, "Minimizar", onClick = { nav.popBackStack() }, size = 44.dp)
            Text(
                if (now.isBuffering) "Cargando…" else "Podcast",
                style = body(12, color = AM.Muted),
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            RoundIconButton(Icons.Rounded.Share, "Compartir", onClick = {
                val text = "Escuchando \"${episode.title}\" de ${episode.podcastTitle} en Antena Mundo"
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                runCatching { context.startActivity(Intent.createChooser(send, "Compartir episodio")) }
            }, size = 44.dp)
        }

        Box(
            Modifier
                .padding(top = 20.dp)
                .fillMaxWidth(0.8f)
                .aspectRatio(1f)
        ) {
            Artwork(episode.artwork, episode.podcastTitle, 280.dp, modifier = Modifier.fillMaxSize(), corner = 28.dp)
        }

        Spacer(Modifier.height(20.dp))
        Text(episode.title, style = display(19), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(episode.podcastTitle, style = body(13, color = AM.Muted), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))

        Slider(
            value = shown,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { player.seekTo((it * duration).toLong()) }
                dragging = null
            },
            colors = SliderDefaults.colors(
                thumbColor = AM.Cyan,
                activeTrackColor = AM.Cyan,
                inactiveTrackColor = AM.Line,
            ),
            modifier = Modifier.padding(top = 18.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(clock(shownMs), style = body(11, color = AM.Muted), modifier = Modifier.weight(1f))
            if (duration > 0) Text("-" + clock(duration - shownMs), style = body(11, color = AM.Muted))
        }

        Row(
            Modifier.padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.Rounded.Replay10, "Atrás 10 segundos", onClick = { player.seekBy(-10_000) }, size = 58.dp)
            RoundIconButton(
                if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (now.isPlaying) "Pausar" else "Reproducir",
                onClick = player::togglePlay,
                size = 82.dp,
                background = AM.Text,
                tint = AM.Night,
            )
            RoundIconButton(Icons.Rounded.Forward30, "Adelantar 30 segundos", onClick = { player.seekBy(30_000) }, size = 58.dp)
        }

        Row(
            Modifier.padding(top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(speedLabel(now.speed), selected = now.speed != 1f, onClick = player::cycleSpeed)
            Pill(sleepLabel, selected = sleepActive, onClick = { nav.navigate("sleep") })
            RoundIconButton(Icons.Rounded.Bedtime, "Temporizador", onClick = { nav.navigate("sleep") }, size = 40.dp)
        }

        if (episode.description.isNotBlank()) {
            Text(
                episode.description,
                style = body(13, color = AM.Muted),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 16.dp),
            )
        }
    }
}

private fun speedLabel(speed: Float): String {
    val s = if (speed % 1f == 0f) "${speed.toInt()}" else "%.2f".format(speed).trimEnd('0')
    return "${s}x"
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
