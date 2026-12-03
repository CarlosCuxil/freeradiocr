package com.calin.antenamundo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.calin.antenamundo.AntenaApp
import com.calin.antenamundo.data.Podcast
import com.calin.antenamundo.data.countryName
import com.calin.antenamundo.data.deviceCountry
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.PodcastsViewModel
import com.calin.antenamundo.ui.components.Artwork
import com.calin.antenamundo.ui.components.LoadingBox
import com.calin.antenamundo.ui.components.MessageBox
import com.calin.antenamundo.ui.components.SectionTitle
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import androidx.compose.ui.platform.LocalContext

fun NavController.openPodcast(context: android.content.Context, podcast: Podcast) {
    (context.applicationContext as AntenaApp).podcasts.remember(podcast)
    navigate("podcast/${podcast.id}")
}

@Composable
fun PodcastsScreen(
    nav: NavController,
    player: PlayerViewModel,
    lib: LibraryViewModel,
    vm: PodcastsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val ui by vm.state.collectAsStateWithLifecycle()
    val followed by lib.followedPodcasts.collectAsStateWithLifecycle()
    val inProgress by lib.episodesInProgress.collectAsStateWithLifecycle()
    val progress by lib.episodeProgress.collectAsStateWithLifecycle()
    val searching = ui.query.trim().length >= 2

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        full {
            Column {
                Text("Podcasts", style = display(24), modifier = Modifier.padding(top = 16.dp, start = 4.dp))
                OutlinedTextField(
                    value = ui.query,
                    onValueChange = vm::setQuery,
                    singleLine = true,
                    placeholder = { Text("Busca un podcast o tema", style = body(15, color = AM.Muted)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AM.Muted) },
                    trailingIcon = {
                        if (ui.query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda", tint = AM.Text)
                            }
                        }
                    },
                    textStyle = body(15),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AM.Cyan,
                        unfocusedBorderColor = AM.Line,
                        focusedContainerColor = AM.Card,
                        unfocusedContainerColor = AM.Card,
                        cursorColor = AM.Cyan,
                        focusedTextColor = AM.Text,
                        unfocusedTextColor = AM.Text,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
        }

        if (searching) {
            full { Text("Resultados", style = body(12, color = AM.Muted), modifier = Modifier.padding(start = 4.dp)) }
            items(ui.results, key = { "r" + it.id }) { p -> PodcastTile(p) { nav.openPodcast(context, p) } }
            if (ui.searching) full { LoadingBox() }
            if (!ui.searching && ui.results.isEmpty()) {
                full { MessageBox(if (ui.searchError) "No pudimos buscar. Revisa tu conexión." else "No encontramos podcasts con esa búsqueda.") }
            }
            return@LazyVerticalGrid
        }

        if (inProgress.isNotEmpty()) {
            full { SectionTitle("Seguir escuchando") }
            full {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(inProgress, key = { it.id }) { ep ->
                        val saved = progress[ep.id] ?: 0L
                        val fraction = if (ep.durationSec > 0) (saved / (ep.durationSec * 1000f)).coerceIn(0f, 1f) else 0f
                        Column(
                            Modifier
                                .width(150.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    player.playEpisode(ep, inProgress)
                                    nav.navigate("player")
                                }
                        ) {
                            Artwork(ep.artwork, ep.podcastTitle, 150.dp, corner = 18.dp)
                            LinearProgressIndicator(
                                progress = { fraction },
                                color = AM.Cyan,
                                trackColor = AM.Line,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                            )
                            Text(ep.title, style = body(12, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            Text(ep.podcastTitle, style = body(11, color = AM.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (followed.isNotEmpty()) {
            full { SectionTitle("Los que sigues") }
            items(followed, key = { "f" + it.id }) { p -> PodcastTile(p) { nav.openPodcast(context, p) } }
        }

        full { SectionTitle("Top en ${countryName(deviceCountry())}") }
        if (ui.topLoading && ui.top.isEmpty()) full { LoadingBox() }
        if (ui.topError && ui.top.isEmpty()) {
            full { MessageBox("No pudimos cargar los podcasts populares.", "Reintentar", vm::loadTop) }
        }
        items(ui.top, key = { "t" + it.id }) { p -> PodcastTile(p) { nav.openPodcast(context, p) } }
        full {
            Text(
                "Podcasts gratis del directorio de Apple Podcasts y del RSS de cada programa.",
                style = body(11, color = AM.Muted),
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }
    }
}

private fun LazyGridScope.full(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
fun PodcastTile(podcast: Podcast, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
        ) {
            Artwork(podcast.artwork, podcast.title, 110.dp, modifier = Modifier.fillMaxSize(), corner = 18.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(podcast.title, style = body(12, FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(podcast.author, style = body(11, color = AM.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PodcastRow(podcast: Podcast, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AM.Card)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Artwork(podcast.artwork, podcast.title, 48.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(podcast.title, style = body(14, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(podcast.author, style = body(12, color = AM.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
