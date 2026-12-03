package com.calin.antenamundo.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.calin.antenamundo.playback.PlaybackStatus
import com.calin.antenamundo.ui.components.BottomNav
import com.calin.antenamundo.ui.components.MiniPlayer
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.components.navTabs
import com.calin.antenamundo.ui.screens.ExploreScreen
import com.calin.antenamundo.ui.screens.HomeScreen
import com.calin.antenamundo.ui.screens.LibraryScreen
import com.calin.antenamundo.ui.screens.PlayerScreen
import com.calin.antenamundo.ui.screens.PodcastScreen
import com.calin.antenamundo.ui.screens.PodcastsScreen
import com.calin.antenamundo.ui.screens.WorldScreen
import com.calin.antenamundo.ui.screens.SettingsScreen
import com.calin.antenamundo.ui.screens.SleepScreen
import com.calin.antenamundo.ui.screens.StationListScreen
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.AntenaTheme
import com.calin.antenamundo.ui.theme.body

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            AntenaTheme {
                AntenaRoot()
            }
        }
    }
}

/** Abre la pantalla de una lista de emisoras: por país, género, idioma o una lista propia. */
fun NavController.openList(kind: String, value: String, title: String) {
    navigate("list/$kind/${Uri.encode(value)}/${Uri.encode(title)}")
}

@Composable
fun AntenaRoot() {
    val player: PlayerViewModel = viewModel()
    val lib: LibraryViewModel = viewModel()
    val nav = rememberNavController()
    val now by player.state.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val alarmRinging by PlaybackStatus.alarmRinging.collectAsStateWithLifecycle()

    NotificationPermission()

    Box(
        Modifier
            .fillMaxSize()
            .background(AM.Night)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            if (alarmRinging) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(AM.Pink)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Despertador sonando",
                        style = body(14, FontWeight.SemiBold, AM.Night),
                        modifier = Modifier.weight(1f),
                    )
                    Pill("Detener", selected = false, onClick = player::stopAlarm)
                }
            }
            NavHost(
                navController = nav,
                startDestination = "home",
                modifier = Modifier.weight(1f),
            ) {
                composable("home") { HomeScreen(nav, player, lib) }
                composable("world") { WorldScreen(nav, player, lib) }
                composable("explore") { ExploreScreen(nav, player, lib) }
                composable("podcasts") { PodcastsScreen(nav, player, lib) }
                composable(
                    "podcast/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { PodcastScreen(nav, player, lib) }
                composable("library") { LibraryScreen(nav, player, lib) }
                composable("settings") { SettingsScreen(nav, lib) }
                composable("player") { PlayerScreen(nav, player, lib) }
                composable("sleep") { SleepScreen(nav, player, lib) }
                composable(
                    "list/{kind}/{value}/{title}",
                    arguments = listOf(
                        navArgument("kind") { type = NavType.StringType },
                        navArgument("value") { type = NavType.StringType },
                        navArgument("title") { type = NavType.StringType },
                    ),
                ) { StationListScreen(nav, player, lib) }
            }
            if (route != "player" && now.hasMedia) {
                MiniPlayer(now, onOpen = { nav.navigate("player") }, onToggle = player::togglePlay)
            }
            if (navTabs.any { it.route == route }) {
                BottomNav(route) { target ->
                    nav.navigate(target) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
