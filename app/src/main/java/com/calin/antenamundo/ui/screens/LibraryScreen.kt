package com.calin.antenamundo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.calin.antenamundo.data.Station
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.StationListViewModel
import com.calin.antenamundo.ui.components.MessageBox
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.StationLogo
import com.calin.antenamundo.ui.openList
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display

private val LIBRARY_TABS = listOf("Favoritas", "Recientes", "Listas")

@Composable
fun LibraryScreen(nav: NavController, player: PlayerViewModel, lib: LibraryViewModel) {
    val favorites by lib.favorites.collectAsStateWithLifecycle()
    val recents by lib.recents.collectAsStateWithLifecycle()
    val lists by lib.lists.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(0) }
    var creating by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Text("Mis ondas", style = display(24), modifier = Modifier.padding(start = 20.dp, top = 16.dp))
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LIBRARY_TABS.forEachIndexed { i, label -> Pill(label, selected = tab == i, onClick = { tab = i }) }
        }

        when (tab) {
            0 -> StationGrid(
                stations = favorites,
                empty = "Toca el corazón en cualquier radio para guardarla aquí.",
                onPlay = { s -> player.play(s, favorites) },
            )
            1 -> StationGrid(
                stations = recents,
                empty = "Aquí aparecerán las radios que escuches.",
                onPlay = { s -> player.play(s, recents) },
                footer = { Pill("Borrar historial", selected = false, onClick = lib::clearRecents) },
            )
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, AM.Line2, RoundedCornerShape(16.dp))
                            .clickable { creating = true }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = AM.Cyan)
                        Text("Nueva lista", style = body(14, FontWeight.SemiBold), modifier = Modifier.padding(start = 10.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if (lists.isEmpty()) {
                    item { MessageBox("Crea listas como \"Para el carro\" o \"Para dormir\". También aparecen en Android Auto.") }
                }
                items(lists, key = { it.id }) { l ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(AM.Card)
                            .clickable { nav.openList(StationListViewModel.KIND_USER_LIST, l.id, l.name) }
                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AM.Cyan),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("${l.stations.size}", style = display(14, FontWeight.Bold, AM.Night))
                        }
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(l.name, style = body(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                l.stations.take(3).joinToString(", ") { it.displayName }.ifBlank { "Vacía" },
                                style = body(12, color = AM.Muted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { lib.deleteList(l.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Borrar lista ${l.name}", tint = AM.Muted)
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        var name by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false },
            containerColor = AM.Card,
            title = { Text("Nueva lista", style = display(16)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nombre") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AM.Cyan,
                        unfocusedBorderColor = AM.Line,
                        cursorColor = AM.Cyan,
                        focusedLabelColor = AM.Cyan,
                    ),
                )
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    lib.createList(name)
                    creating = false
                }) { Text("Crear", color = AM.Cyan) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("Cancelar", color = AM.Muted) } },
        )
    }
}

@Composable
private fun StationGrid(
    stations: List<Station>,
    empty: String,
    onPlay: (Station) -> Unit,
    footer: (@Composable () -> Unit)? = null,
) {
    if (stations.isEmpty()) {
        MessageBox(empty)
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(stations, key = { it.id }) { s ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onPlay(s) }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                ) {
                    StationLogo(s, 100.dp, modifier = Modifier.fillMaxSize(), corner = 24.dp)
                }
                Text(
                    s.displayName,
                    style = body(12, FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(s.country.ifBlank { s.countryCode }, style = body(11, color = AM.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (footer != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { footer() }
            }
        }
    }
}
