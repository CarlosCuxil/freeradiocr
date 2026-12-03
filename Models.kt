package com.calin.antenamundo.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

val AntenaJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
}

/** Una emisora tal como la entrega el catálogo abierto de Radio Browser. */
@Serializable
data class Station(
    @SerialName("stationuuid") val id: String,
    val name: String = "",
    val url: String = "",
    @SerialName("url_resolved") val urlResolved: String = "",
    val homepage: String = "",
    /** Logo oficial de la emisora (normalmente tomado de su propia web). */
    val favicon: String = "",
    val tags: String = "",
    val country: String = "",
    @SerialName("countrycode") val countryCode: String = "",
    val state: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val hls: Int = 0,
    @SerialName("lastcheckok") val lastCheckOk: Int = 1,
    @SerialName("clickcount") val clickCount: Int = 0,
    val votes: Int = 0,
    @SerialName("geo_lat") val geoLat: Double? = null,
    @SerialName("geo_long") val geoLong: Double? = null,
) {
    val streamUrl: String get() = urlResolved.ifBlank { url }

    val displayName: String get() = name.trim().ifBlank { "Radio sin nombre" }

    val place: String
        get() = listOf(state.trim(), country.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")

    val tagList: List<String>
        get() = tags.split(',').map { it.trim() }.filter { it.isNotBlank() }

    val quality: String
        get() = buildString {
            if (codec.isNotBlank()) append(codec.uppercase(Locale.ROOT))
            if (bitrate > 0) {
                if (isNotEmpty()) append(" · ")
                append("$bitrate kbps")
            }
        }

    val initials: String
        get() {
            val words = displayName.split(' ', '-', '_', '/')
                .map { w -> w.filter { it.isLetterOrDigit() } }
                .filter { it.isNotBlank() }
            val first = words.firstOrNull() ?: return "FM"
            if (first.length <= 4 && first.all { it.isUpperCase() || it.isDigit() }) return first
            val letters = words.filter { it.first().isLetter() }.take(2).joinToString("") { it.first().uppercase() }
            return letters.ifBlank { first.take(3).uppercase() }
        }
}

@Serializable
data class Country(
    val name: String = "",
    @SerialName("iso_3166_1") val code: String = "",
    @SerialName("stationcount") val stationCount: Int = 0,
)

@Serializable
data class Tag(
    val name: String = "",
    @SerialName("stationcount") val stationCount: Int = 0,
)

@Serializable
data class Language(
    val name: String = "",
    @SerialName("stationcount") val stationCount: Int = 0,
)

@Serializable
data class ServerInfo(val name: String = "")

/** Lista creada por el usuario ("Para el carro", "Para dormir"...). */
@Serializable
data class StationList(
    val id: String,
    val name: String,
    val stations: List<Station> = emptyList(),
)

/** Despertador con radio. days usa 1 = lunes ... 7 = domingo. */
@Serializable
data class AlarmConfig(
    val enabled: Boolean = false,
    val hour: Int = 6,
    val minute: Int = 30,
    val days: List<Int> = listOf(1, 2, 3, 4, 5),
    val station: Station? = null,
    val rampUp: Boolean = true,
)

data class AppSettings(
    val userName: String = "",
    val autoReconnect: Boolean = true,
    val pauseOnDisconnect: Boolean = true,
    val hideBroken: Boolean = true,
    val sleepFade: Boolean = true,
    val eqPreset: String = "normal",
    /** En el globo: cambiar de radio automáticamente al mover. */
    val tuneOnMove: Boolean = true,
)

/** Curvas del ecualizador (en dB) según la frecuencia de cada banda. */
object EqPresets {
    val all = listOf(
        "normal" to "Normal",
        "bass" to "Más bajos",
        "voice" to "Voz clara",
        "car" to "Carro",
        "night" to "Noche",
    )

    fun gainDb(preset: String, hz: Int): Float = when (preset) {
        "bass" -> when {
            hz < 150 -> 6f
            hz < 500 -> 3f
            else -> 0f
        }
        "voice" -> when {
            hz < 150 -> -3f
            hz < 500 -> 0f
            hz < 5000 -> 4f
            else -> 2f
        }
        "car" -> when {
            hz < 150 -> 4f
            hz < 500 -> 1f
            hz < 5000 -> 2f
            else -> 3f
        }
        "night" -> when {
            hz < 150 -> -2f
            hz < 5000 -> 1f
            else -> -2f
        }
        else -> 0f
    }
}

fun deviceCountry(): String =
    Locale.getDefault().country.takeIf { it.length == 2 }?.uppercase(Locale.ROOT) ?: "GT"

fun countryName(code: String): String =
    Locale("", code).getDisplayCountry(Locale.forLanguageTag("es")).ifBlank { code }
