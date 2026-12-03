package com.calin.antenamundo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.calin.antenamundo.data.Station
import com.calin.antenamundo.ui.NowPlaying
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.Unbounded
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display

private val logoInk = listOf(
    Color(0xFFC8102E), Color(0xFF0057B8), Color(0xFF0F6E4F),
    Color(0xFFE5007E), Color(0xFF111111), Color(0xFF6A3FD9),
)

/**
 * Logo oficial de la emisora (viene del catálogo, normalmente de su web).
 * Si no tiene o no carga, muestra sus iniciales en un cuadro blanco.
 */
@Composable
fun StationLogo(station: Station, size: Dp, modifier: Modifier = Modifier, corner: Dp = size * 0.28f) {
    var loaded by remember(station.favicon) { mutableStateOf(false) }
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                station.initials,
                style = TextStyle(
                    fontFamily = Unbounded,
                    fontWeight = FontWeight.Bold,
                    fontSize = (size.value * 0.22f).sp,
                    color = logoInk[Math.floorMod(station.id.hashCode(), logoInk.size)],
                ),
                maxLines = 1,
            )
        }
        if (station.favicon.isNotBlank()) {
            AsyncImage(
                model = station.favicon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(size * 0.08f),
                onSuccess = { loaded = true },
            )
        }
    }
}

/** Portada cuadrada (podcasts y episodios) con respaldo de texto. */
@Composable
fun Artwork(url: String, fallback: String, size: Dp, modifier: Modifier = Modifier, corner: Dp = size * 0.2f) {
    var loaded by remember(url) { mutableStateOf(false) }
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(AM.Raised),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Text(
                fallback.trim().take(2).uppercase(),
                style = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.24f).sp, color = AM.Cyan),
                maxLines = 1,
            )
        }
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true },
            )
        }
    }
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = display(15), modifier = Modifier.weight(1f))
        if (action != null) {
            Text(
                action,
                style = body(12, color = AM.Muted),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }
    }
}

/** Fila horizontal de logos grandes (Inicio). */
@Composable
fun StationCarousel(stations: List<Station>, onClick: (Station) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(stations, key = { it.id }) { s ->
            Column(
                Modifier
                    .width(88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onClick(s) },
            ) {
                Box {
                    StationLogo(s, 88.dp)
                    if (s.countryCode.isNotBlank()) {
                        Text(
                            s.countryCode,
                            style = body(9, FontWeight.SemiBold),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .clip(RoundedCornerShape(5.dp))
                                .background(AM.Night)
                                .border(1.dp, AM.Line2, RoundedCornerShape(5.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(s.displayName, style = body(12), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Fila de lista con logo, nombre, lugar y corazón. */
@Composable
fun StationRow(
    station: Station,
    isCurrent: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isCurrent) AM.Card else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(station, 52.dp)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(station.displayName, style = body(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOf(station.place, station.tagList.take(2).joinToString(", "))
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(sub, style = body(12, color = AM.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (isCurrent) EqualizerBars()
        if (trailing != null) {
            trailing()
        } else {
            IconButton(onClick = onFavorite) {
                Icon(
                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isFavorite) "Quitar de Mis ondas" else "Guardar en Mis ondas",
                    tint = if (isFavorite) AM.Cyan else AM.Muted,
                )
            }
        }
    }
}

@Composable
fun EqualizerBars(color: Color = AM.Cyan) {
    Row(
        Modifier
            .height(16.dp)
            .padding(end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(10, 16, 7).forEach { h ->
            Box(
                Modifier
                    .width(3.dp)
                    .height(h.dp)
                    .background(color)
            )
        }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        style = body(13, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) AM.Night else AM.Text),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) AM.Cyan else AM.Card)
            .border(1.dp, if (selected) AM.Cyan else AM.Line, RoundedCornerShape(18.dp))
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    size: Dp = 48.dp,
    background: Color = AM.Card,
    tint: Color = AM.Text,
    enabled: Boolean = true,
) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(size * 0.45f))
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = AM.Cyan, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun MessageBox(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, AM.Line2, RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(text, style = body(13, color = AM.Muted))
        if (action != null) {
            Spacer(Modifier.height(10.dp))
            Pill(action, selected = true, onClick = onAction)
        }
    }
}

@Composable
fun MiniPlayer(now: NowPlaying, onOpen: () -> Unit, onToggle: () -> Unit) {
    val station = now.station
    val episode = now.episode
    if (station == null && episode == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(AM.Raised)
            .border(1.dp, AM.Line2, RoundedCornerShape(20.dp))
            .clickable(onClickLabel = "Abrir reproductor", onClick = onOpen)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (station != null) StationLogo(station, 44.dp) else Artwork(episode?.artwork.orEmpty(), episode?.podcastTitle.orEmpty(), 44.dp)
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(
                station?.displayName ?: episode?.title.orEmpty(),
                style = body(13, FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = when {
                now.hasError -> "Reconectando…"
                now.isBuffering -> "Conectando…"
                now.song != null -> now.song
                episode != null -> episode.podcastTitle
                now.isPlaying -> "Sonando en segundo plano"
                else -> "En pausa"
            }
            Text(sub, style = body(11, color = AM.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RoundIconButton(
            icon = if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            description = if (now.isPlaying) "Pausar" else "Reproducir",
            onClick = onToggle,
            size = 42.dp,
            background = AM.Text,
            tint = AM.Night,
        )
    }
}

data class NavTab(val route: String, val label: String, val icon: ImageVector)

val navTabs = listOf(
    NavTab("home", "Inicio", Icons.Rounded.Home),
    NavTab("world", "Mundo", Icons.Rounded.Public),
    NavTab("explore", "Explorar", Icons.Rounded.Search),
    NavTab("podcasts", "Podcasts", Icons.Rounded.Podcasts),
    NavTab("library", "Mis ondas", Icons.Rounded.Favorite),
)

@Composable
fun BottomNav(current: String?, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        navTabs.forEach { tab ->
            val selected = current == tab.route
            Column(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Tab, onClick = { onSelect(tab.route) })
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tab.icon, contentDescription = null, tint = if (selected) AM.Cyan else AM.Muted, modifier = Modifier.size(24.dp))
                Text(tab.label, style = body(11, color = if (selected) AM.Cyan else AM.Muted))
            }
        }
    }
}
