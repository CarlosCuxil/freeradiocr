package com.calin.antenamundo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.calin.antenamundo.data.EPISODE_FINISHED
import com.calin.antenamundo.data.Episode
import com.calin.antenamundo.data.formatDuration
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.PodcastDetailViewModel
import com.calin.antenamundo.ui.components.Artwork
import com.calin.antenamundo.ui.components.LoadingBox
import com.calin.antenamundo.ui.components.MessageBox
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es"))

@Composable
fun PodcastScreen(
    nav: NavController,
    player: PlayerViewModel,
    lib: LibraryViewModel,
    vm: PodcastDetailViewModel = viewModel(),
) {
    val podcast by vm.podcast.collectAsStateWithLifecycle()
    val episodes by vm.episodes.collectAsStateWithLifecycle()
    val description by vm.description.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val failed by vm.failed.collectAsStateWithLifecycle()
    val followed by lib.followedPodcasts.collectAsStateWithLifecycle()
    val progress by lib.episodeProgress.collectAsStateWithLifecycle()
    val now by player.state.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
        item {
            Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
                RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", onClick = { nav.popBackStack() }, size = 44.dp)
            }
        }
        val p = podcast
        if (p != null) {
            item {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(p.artwork, p.title, 120.dp, corner = 22.dp)
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(start = 16.dp)
                    ) {
                        Text(p.title, style = display(18), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(p.author, style = body(13, color = AM.Muted), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (p.genre.isNotBlank()) Text(p.genre, style = body(12, color = AM.Cyan))
                        Spacer(Modifier.height(10.dp))
                        val isFollowed = followed.any { it.id == p.id }
                        Pill(if (isFollowed) "Siguiendo ✓" else "Seguir", selected = isFollowed, onClick = { lib.toggleFollow(p) })
                    }
                }
            }
            if (description.isNotBlank()) {
                item {
                    Text(
                        description,
                        style = body(13, color = AM.Muted),
                        maxLines = if (expanded) 30 else 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 20.dp)
                            .clickable { expanded = !expanded },
                    )
                }
            }
            if (episodes.isNotEmpty()) {
                item {
                    Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${episodes.size} episodios", style = display(14), modifier = Modifier.weight(1f))
                        Pill("Último episodio", selected = true, onClick = {
                            player.playEpisode(episodes.first(), episodes)
                            nav.navigate("player")
                        })
                    }
                }
            }
        }

        items(episodes, key = { it.id }) { ep ->
            EpisodeRow(
                episode = ep,
                saved = progress[ep.id] ?: 0L,
                isCurrent = now.episode?.id == ep.id,
                isPlaying = now.episode?.id == ep.id && now.isPlaying,
                onClick = {
                    if (now.episode?.id == ep.id) {
                        player.togglePlay()
                    } else {
                        player.playEpisode(ep, episodes)
                        nav.navigate("player")
                    }
                },
            )
        }

        if (loading && episodes.isEmpty()) item { LoadingBox() }
        if (failed && episodes.isEmpty()) {
            item { MessageBox("No pudimos cargar los episodios de este podcast.", "Reintentar") { vm.load(force = true) } }
        }
    }
}

@Composable
private fun EpisodeRow(episode: Episode, saved: Long, isCurrent: Boolean, isPlaying: Boolean, onClick: () -> Unit) {
    val finished = saved == EPISODE_FINISHED
    val total = episode.durationSec * 1000
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) AM.Card else AM.Night)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val meta = listOf(
                if (episode.pubDate > 0) DATE_FORMAT.format(Instant.ofEpochMilli(episode.pubDate).atZone(ZoneId.systemDefault())) else "",
                formatDuration(episode.durationSec),
            ).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, style = body(11, color = AM.Muted))
            Text(
                episode.title,
                style = body(14, FontWeight.SemiBold, if (finished) AM.Muted else AM.Text),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!finished && saved > 0 && total > 0) {
                LinearProgressIndicator(
                    progress = { (saved / total.toFloat()).coerceIn(0f, 1f) },
                    color = AM.Cyan,
                    trackColor = AM.Line,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth(0.6f),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        if (finished && !isCurrent) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Escuchado", tint = AM.Muted, modifier = Modifier.size(28.dp))
        } else {
            RoundIconButton(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (isPlaying) "Pausar" else "Escuchar",
                onClick = onClick,
                size = 40.dp,
                background = if (isCurrent) AM.Cyan else AM.Card,
                tint = if (isCurrent) AM.Night else AM.Text,
            )
        }
    }
}
