package com.calin.antenamundo.ui.screens

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.calin.antenamundo.data.countryName
import com.calin.antenamundo.ui.ExploreTab
import com.calin.antenamundo.ui.ExploreViewModel
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.components.LoadingBox
import com.calin.antenamundo.ui.components.MessageBox
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.StationRow
import com.calin.antenamundo.ui.openList
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import java.util.Locale

@Composable
fun ExploreScreen(
    nav: NavController,
    player: PlayerViewModel,
    lib: LibraryViewModel,
    vm: ExploreViewModel = viewModel(),
) {
    val ui by vm.state.collectAsStateWithLifecycle()
    val now by player.state.collectAsStateWithLifecycle()
    val favorites by lib.favorites.collectAsStateWithLifecycle()

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(vm::setQuery)
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = ui.query,
            onValueChange = vm::setQuery,
            singleLine = true,
            placeholder = { Text("Emisora, ciudad o género", style = body(15, color = AM.Muted)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AM.Muted) },
            trailingIcon = {
                if (ui.query.isNotEmpty()) {
                    IconButton(onClick = { vm.setQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda", tint = AM.Text)
                    }
                } else {
                    IconButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Di el nombre de una radio")
                        runCatching { voice.launch(intent) }
                    }) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Buscar por voz", tint = AM.Text)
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
                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )

        // Pestañas
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AM.Deep)
                .padding(4.dp),
        ) {
            ExploreTab.entries.forEach { tab ->
                val selected = tab == ui.tab
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) AM.Text else AM.Deep)
                        .clickable(role = Role.Tab) { vm.setTab(tab) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.label,
                        style = body(13, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) AM.Night else AM.Muted),
                        maxLines = 1,
                    )
                }
            }
        }

        if (ui.tab == ExploreTab.Stations) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill("Solo las que funcionan", ui.onlyWorking, vm::toggleOnlyWorking)
                Pill("Alta calidad", ui.highQuality, vm::toggleHighQuality)
                Pill("De mi país", ui.nearMe, vm::toggleNearMe)
            }
        }

        val filter = ui.query.trim().lowercase(Locale.ROOT)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            when (ui.tab) {
                ExploreTab.Stations -> {
                    item {
                        Text(
                            if (filter.isBlank()) "Las más escuchadas" else "Resultados para «${ui.query.trim()}»",
                            style = body(12, color = AM.Muted),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        )
                    }
                    items(ui.stations, key = { it.id }) { s ->
                        StationRow(
                            station = s,
                            isCurrent = now.station?.id == s.id,
                            isFavorite = favorites.any { it.id == s.id },
                            onClick = { player.play(s, ui.stations) },
                            onFavorite = { lib.toggleFavorite(s) },
                        )
                    }
                    if (ui.loading) item { LoadingBox() }
                    if (!ui.loading && ui.stations.isEmpty() && !ui.error) {
                        item { MessageBox("No encontramos radios con esa búsqueda. Prueba otro nombre o un género.") }
                    }
                    if (!ui.loading && ui.canLoadMore) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                Pill("Cargar más", selected = false, onClick = vm::loadMore)
                            }
                        }
                    }
                }

                ExploreTab.Countries -> {
                    val list = ui.countries.filter {
                        filter.isBlank() || it.name.lowercase(Locale.ROOT).contains(filter) ||
                            countryName(it.code).lowercase().contains(filter)
                    }
                    items(list, key = { it.code }) { c ->
                        CatalogRow(
                            badge = c.code.uppercase(Locale.ROOT),
                            title = countryName(c.code),
                            count = c.stationCount,
                            onClick = { nav.openList("country", c.code, countryName(c.code)) },
                        )
                    }
                    if (ui.loading) item { LoadingBox() }
                }

                ExploreTab.Genres -> {
                    val list = ui.tags.filter { filter.isBlank() || it.name.contains(filter) }
                    items(list, key = { it.name }) { t ->
                        CatalogRow(
                            badge = "#",
                            title = t.name.replaceFirstChar { it.titlecase() },
                            count = t.stationCount,
                            onClick = { nav.openList("tag", t.name, t.name.replaceFirstChar { it.titlecase() }) },
                        )
                    }
                    if (ui.loading) item { LoadingBox() }
                }

                ExploreTab.Languages -> {
                    val list = ui.languages.filter { filter.isBlank() || it.name.contains(filter) }
                    items(list, key = { it.name }) { l ->
                        CatalogRow(
                            badge = l.name.take(2).uppercase(Locale.ROOT),
                            title = l.name.replaceFirstChar { it.titlecase() },
                            count = l.stationCount,
                            onClick = { nav.openList("language", l.name, l.name.replaceFirstChar { it.titlecase() }) },
                        )
                    }
                    if (ui.loading) item { LoadingBox() }
                }
            }
            if (ui.error) {
                item { MessageBox("No pudimos conectar con el catálogo de radios.", "Reintentar", vm::retry) }
            }
        }
    }
}

@Composable
private fun CatalogRow(badge: String, title: String, count: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(AM.Card),
            contentAlignment = Alignment.Center,
        ) {
            Text(badge, style = display(12, FontWeight.Bold, AM.Cyan))
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 14.dp)
        ) {
            Text(title, style = body(15, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count radios", style = body(12, color = AM.Muted))
        }
    }
}
