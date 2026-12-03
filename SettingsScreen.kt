package com.calin.antenamundo.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.calin.antenamundo.ui.components.RoundIconButton
import com.calin.antenamundo.data.EqPresets
import com.calin.antenamundo.ui.LibraryViewModel
import com.calin.antenamundo.ui.components.Pill
import com.calin.antenamundo.ui.theme.AM
import com.calin.antenamundo.ui.theme.body
import com.calin.antenamundo.ui.theme.display
import kotlinx.coroutines.delay

private val EQ_PREVIEW = listOf(60 to "60", 230 to "230", 910 to "910", 3600 to "3.6k", 14000 to "14k")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(nav: NavController, lib: LibraryViewModel) {
    val settings by lib.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var name by remember { mutableStateOf<String?>(null) }

    // Guarda el nombre medio segundo después de dejar de escribir
    LaunchedEffect(name) {
        val typed = name ?: return@LaunchedEffect
        delay(500)
        lib.updateSettings { it.copy(userName = typed.trim()) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", onClick = { nav.popBackStack() }, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Text("Ajustes", style = display(24))
        }

        Section("Tu nombre") {
            OutlinedTextField(
                value = name ?: settings.userName,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Para saludarte en Inicio", style = body(14, color = AM.Muted)) },
                textStyle = body(15),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AM.Cyan,
                    unfocusedBorderColor = AM.Line,
                    cursorColor = AM.Cyan,
                    focusedTextColor = AM.Text,
                    unfocusedTextColor = AM.Text,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Section("Ecualizador") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom,
            ) {
                EQ_PREVIEW.forEach { (hz, label) ->
                    val db = EqPresets.gainDb(settings.eqPreset, hz)
                    val level = ((db + 6f) / 12f).coerceIn(0.05f, 1f)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .width(8.dp)
                                .height(70.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(AM.Grid),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(level)
                                    .background(AM.Cyan)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(label, style = body(10, color = AM.Muted))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EqPresets.all.forEach { (id, label) ->
                    Pill(label, selected = settings.eqPreset == id, onClick = { lib.updateSettings { it.copy(eqPreset = id) } })
                }
            }
        }

        Section("Reproducción") {
            SwitchRow("Reconexión automática", settings.autoReconnect, "Si se cae el internet, la radio vuelve sola") { v ->
                lib.updateSettings { it.copy(autoReconnect = v) }
            }
            SwitchRow("Pausar al desconectar audífonos", settings.pauseOnDisconnect, "Evita que suene en voz alta por sorpresa") { v ->
                lib.updateSettings { it.copy(pauseOnDisconnect = v) }
            }
            SwitchRow("Ocultar radios caídas", settings.hideBroken, "Solo muestra emisoras que funcionaron en la última revisión") { v ->
                lib.updateSettings { it.copy(hideBroken = v) }
            }
            SwitchRow("Bajar volumen al dormir", settings.sleepFade, "El temporizador apaga la radio suavemente") { v ->
                lib.updateSettings { it.copy(sleepFade = v) }
            }
        }

        Section("Que nunca se corte") {
            Text(
                "Algunos teléfonos (Samsung, Xiaomi, Huawei…) cierran apps en segundo plano para ahorrar batería. " +
                    "Quita la optimización de batería para Antena Mundo y sonará sin interrupciones.",
                style = body(12, color = AM.Muted),
            )
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(AM.Card)
                    .border(1.dp, AM.Line, RoundedCornerShape(16.dp))
                    .clickable {
                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                        runCatching { context.startActivity(intent) }.onFailure { runCatching { context.startActivity(fallback) } }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = AM.Yellow)
                Text("Abrir ajustes de batería", style = body(14, FontWeight.SemiBold), modifier = Modifier.padding(start = 10.dp))
            }
        }

        Section("Acerca de") {
            Text(
                "Catálogo mundial de radios: Radio Browser (radio-browser.info), mantenido por la comunidad. " +
                    "Los logos y transmisiones pertenecen a cada emisora.",
                style = body(12, color = AM.Muted),
            )
            Spacer(Modifier.height(16.dp))
            Text("antena·mundo v1.1 · hecho por Calin en Guatemala", style = body(12, color = AM.Muted))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(AM.Deep)
            .border(1.dp, AM.Line, RoundedCornerShape(22.dp))
            .padding(16.dp),
    ) {
        Text(title, style = display(14))
        Spacer(Modifier.height(10.dp))
        content()
    }
}
