package com.calin.antenamundo.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.PlayerViewModel
import com.calin.antenamundo.ui.StationListViewModel
import com.calin.antenamundo.ui.components.LoadingBox
import com.calin.antenamundo.ui.components.MessageBox
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.ui.components.StationRow
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display

@Composable
fun StationListScreen(
    nav: NavController,
    player: PlayerViewModel,
    lib: LibraryViewModel,
    vm: StationListViewModel = viewModel(),
) {
    val stations by vm.stations.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val now by player.state.collectAsStateWithLifecycle()
    val favorites by lib.favorites.collectAsStateWithLifecycle()
    val isUserList = vm.kind == StationListViewModel.KIND_USER_LIST

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", onClick = { nav.popBackStack() }, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(vm.title, style = display(20), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (stations.isNotEmpty()) Text("${stations.size} radios", style = body(12, color = AM.Muted))
            }
            if (stations.isNotEmpty()) {
                RoundIconButton(
                    Icons.Rounded.Shuffle,
                    "Reproducir en orden aleatorio",
                    onClick = {
                        val shuffled = stations.shuffled()
                        player.play(shuffled.first(), shuffled)
                        nav.navigate("player")
                    },
                    size = 44.dp,
                    background = AM.Cyan,
                    tint = AM.Night,
                )
            }
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(stations, key = { it.id }) { s ->
                StationRow(
                    station = s,
                    isCurrent = now.station?.id == s.id,
                    isFavorite = favorites.any { it.id == s.id },
                    onClick = { player.play(s, stations) },
                    onFavorite = { lib.toggleFavorite(s) },
                    trailing = if (isUserList) {
                        {
                            IconButton(onClick = { lib.removeFromList(vm.value, s.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar de la lista", tint = AM.Muted)
                            }
                        }
                    } else {
                        null
                    },
                )
            }
            if (loading) item { LoadingBox() }
            if (error) item { MessageBox("No pudimos cargar las radios.", "Reintentar", vm::load) }
            if (!loading && !error && stations.isEmpty()) {
                item {
                    MessageBox(
                        if (isUserList) "Esta lista está vacía. Agrega radios desde el reproductor." else "No hay radios aquí todavía."
                    )
                }
            }
        }
    }
}
