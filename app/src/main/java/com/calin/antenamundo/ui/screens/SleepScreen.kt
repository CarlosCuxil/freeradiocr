package com.calin.antenamundo.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.calin.antenamundo.alarm.AlarmScheduler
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
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SLEEP_OPTIONS = listOf(15, 30, 45, 60, 90)
private val DAY_LABELS = listOf("L", "M", "M", "J", "V", "S", "D")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepScreen(nav: NavController, player: PlayerViewModel, lib: LibraryViewModel) {
    val context = LocalContext.current
    val settings by lib.settings.collectAsStateWithLifecycle()
    val alarm by lib.alarm.collectAsStateWithLifecycle()
    val favorites by lib.favorites.collectAsStateWithLifecycle()
    val recents by lib.recents.collectAsStateWithLifecycle()
    val now by player.state.collectAsStateWithLifecycle()
    val sleepEndsAt by PlaybackStatus.sleepEndsAt.collectAsStateWithLifecycle()

    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var chosenMinutes by remember { mutableStateOf((PlaybackStatus.sleepTotalMs.value / 60_000L).toInt()) }
    var showTime by remember { mutableStateOf(false) }
    var showStations by remember { mutableStateOf(false) }

    LaunchedEffect(sleepEndsAt) {
        while (sleepEndsAt > 0) {
            tick = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val remaining = if (sleepEndsAt > 0) (sleepEndsAt - tick).coerceAtLeast(0) else 0L
    val sleepTotal by PlaybackStatus.sleepTotalMs.collectAsStateWithLifecycle()
    val fraction = if (sleepEndsAt > 0 && sleepTotal > 0) (remaining / sleepTotal.toFloat()).coerceIn(0f, 1f) else 0f

    fun saveAlarm(enabled: Boolean = alarm.enabled, transform: (com.calin.antenamundo.data.AlarmConfig) -> com.calin.antenamundo.data.AlarmConfig = { it }) {
        if (enabled && !AlarmScheduler.canSchedule(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(intent) }
        }
        lib.setAlarm(transform(alarm).copy(enabled = enabled))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", onClick = { nav.popBackStack() }, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Text("Dormir y despertar", style = display(20))
        }

        // ---------- Temporizador
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = 10.dp.toPx()
                        drawArc(AM.Grid, -90f, 360f, false, style = Stroke(stroke))
                        drawArc(AM.Cyan, -90f, 360f * fraction, false, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (sleepEndsAt > 0) formatRemaining(remaining) else "--",
                            style = display(if (sleepEndsAt > 0) 20 else 26, FontWeight.Light),
                        )
                        Text(if (sleepEndsAt > 0) "restante" else "apagado", style = body(11, color = AM.Muted))
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Temporizador", style = display(15))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (sleepEndsAt > 0) "La radio se apagará sola." else "Elige cuánto tiempo quieres escuchar antes de dormir.",
                        style = body(12, color = AM.Muted),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                SLEEP_OPTIONS.forEach { m ->
                    Pill(
                        "$m",
                        selected = sleepEndsAt > 0 && chosenMinutes == m,
                        onClick = {
                            chosenMinutes = m
                            player.setSleepTimer(m)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            if (sleepEndsAt > 0) {
                Spacer(Modifier.height(10.dp))
                Pill("Cancelar temporizador", selected = false, onClick = { player.setSleepTimer(0) })
            }
            if (now.station == null) {
                Spacer(Modifier.height(10.dp))
                Text("Primero pon una radio para usar el temporizador.", style = body(12, color = AM.Muted))
            }
            SwitchRow("Bajar el volumen poco a poco", settings.sleepFade) { v -> lib.updateSettings { it.copy(sleepFade = v) } }
        }

        // ---------- Despertador
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Despertador con radio", style = body(12, color = AM.Muted))
                    Text(
                        formatClock(alarm.hour, alarm.minute),
                        style = display(44, FontWeight.Light),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "Cambiar hora") { showTime = true },
                    )
                }
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = { saveAlarm(enabled = it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = AM.Cyan, checkedThumbColor = AM.Night),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DAY_LABELS.forEachIndexed { i, label ->
                    val day = i + 1
                    val on = day in alarm.days
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (on) AM.Text else AM.Card)
                            .clickable(role = Role.Checkbox) {
                                saveAlarm { cfg ->
                                    cfg.copy(days = if (on) cfg.days - day else (cfg.days + day).sorted())
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = body(13, FontWeight.SemiBold, if (on) AM.Night else AM.Muted))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val alarmStation = alarm.station
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AM.Card)
                    .clickable { showStations = true }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (alarmStation != null) {
                    StationLogo(alarmStation, 44.dp)
                } else {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AM.Grid)
                    )
                }
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(alarmStation?.displayName ?: "Elige la radio", style = body(14, FontWeight.SemiBold))
                    Text("Si no conecta, suena un tono de respaldo", style = body(11, color = AM.Muted))
                }
                Text("Cambiar", style = body(12, color = AM.Cyan))
            }
            SwitchRow("Subir el volumen en 2 minutos", alarm.rampUp) { v -> saveAlarm { it.copy(rampUp = v) } }
            if (alarm.enabled && !AlarmScheduler.canSchedule(context)) {
                Text(
                    "Activa \"Alarmas y recordatorios\" para Antena Mundo en los ajustes del teléfono.",
                    style = body(12, color = AM.Pink),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showTime) {
        val state = rememberTimePickerState(initialHour = alarm.hour, initialMinute = alarm.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTime = false },
            containerColor = AM.Card,
            text = {
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = AM.Deep,
                        selectorColor = AM.Cyan,
                        timeSelectorSelectedContainerColor = AM.Cyan,
                        timeSelectorSelectedContentColor = AM.Night,
                        timeSelectorUnselectedContainerColor = AM.Deep,
                        timeSelectorUnselectedContentColor = AM.Text,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    saveAlarm(enabled = true) { it.copy(hour = state.hour, minute = state.minute) }
                    showTime = false
                }) { Text("Listo", color = AM.Cyan) }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancelar", color = AM.Muted) } },
        )
    }

    if (showStations) {
        val options = (listOfNotNull(now.station) + favorites + recents).distinctBy { it.id }
        AlertDialog(
            onDismissRequest = { showStations = false },
            containerColor = AM.Card,
            title = { Text("¿Con qué radio despertar?", style = display(16)) },
            text = {
                if (options.isEmpty()) {
                    Text("Guarda alguna radio en Mis ondas o pon una a sonar y vuelve aquí.", style = body(13, color = AM.Muted))
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(options, key = { it.id }) { s ->
                            StationOption(s) {
                                saveAlarm { it.copy(station = s) }
                                showStations = false
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showStations = false }) { Text("Cerrar", color = AM.Muted) } },
        )
    }
}

@Composable
private fun StationOption(station: Station, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(station, 40.dp)
        Spacer(Modifier.width(12.dp))
        Text(station.displayName, style = body(14), maxLines = 1)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(AM.Deep)
            .border(1.dp, AM.Line, RoundedCornerShape(24.dp))
            .padding(18.dp),
    ) { content() }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, detail: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = body(14))
            if (detail != null) Text(detail, style = body(11, color = AM.Muted))
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = AM.Cyan, checkedThumbColor = AM.Night),
        )
    }
}

private fun formatClock(hour: Int, minute: Int): String =
    LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es")))
