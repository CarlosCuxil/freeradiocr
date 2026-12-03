package com.calin.antenamundo.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "antena")

private val FAVORITES = stringPreferencesKey("favorites")
private val RECENTS = stringPreferencesKey("recents")
private val LISTS = stringPreferencesKey("lists")
private val ALARM = stringPreferencesKey("alarm")
private val USER_NAME = stringPreferencesKey("user_name")
private val EQ_PRESET = stringPreferencesKey("eq_preset")
private val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
private val PAUSE_ON_DISCONNECT = booleanPreferencesKey("pause_on_disconnect")
private val HIDE_BROKEN = booleanPreferencesKey("hide_broken")
private val SLEEP_FADE = booleanPreferencesKey("sleep_fade")

private const val MAX_RECENTS = 40

/**
 * Todo lo que el usuario guarda: favoritas, historial, listas, despertador y ajustes.
 * Vive en el teléfono y Android lo respalda en la nube (ver data_extraction_rules.xml).
 */
class Library(context: Context) {

    private val store = context.applicationContext.dataStore
    private val stationsSer = ListSerializer(Station.serializer())
    private val listsSer = ListSerializer(StationList.serializer())

    val favorites: Flow<List<Station>> =
        store.data.map { decode(it[FAVORITES], stationsSer).orEmpty() }.distinctUntilChanged()

    val recents: Flow<List<Station>> =
        store.data.map { decode(it[RECENTS], stationsSer).orEmpty() }.distinctUntilChanged()

    val lists: Flow<List<StationList>> =
        store.data.map { decode(it[LISTS], listsSer).orEmpty() }.distinctUntilChanged()

    val alarm: Flow<AlarmConfig> =
        store.data.map { decode(it[ALARM], AlarmConfig.serializer()) ?: AlarmConfig() }.distinctUntilChanged()

    val settings: Flow<AppSettings> =
        store.data.map { readSettings(it) }.distinctUntilChanged()

    suspend fun toggleFavorite(station: Station) {
        store.edit { p ->
            val current = decode(p[FAVORITES], stationsSer).orEmpty()
            val updated = if (current.any { it.id == station.id }) {
                current.filterNot { it.id == station.id }
            } else {
                listOf(station) + current
            }
            p[FAVORITES] = encode(updated, stationsSer)
        }
    }

    suspend fun addRecent(station: Station) {
        store.edit { p ->
            val current = decode(p[RECENTS], stationsSer).orEmpty()
            p[RECENTS] = encode((listOf(station) + current.filterNot { it.id == station.id }).take(MAX_RECENTS), stationsSer)
        }
    }

    suspend fun clearRecents() {
        store.edit { it.remove(RECENTS) }
    }

    suspend fun createList(name: String, first: Station? = null): String {
        val id = UUID.randomUUID().toString()
        store.edit { p ->
            val current = decode(p[LISTS], listsSer).orEmpty()
            p[LISTS] = encode(current + StationList(id, name.trim().ifBlank { "Mi lista" }, listOfNotNull(first)), listsSer)
        }
        return id
    }

    suspend fun deleteList(id: String) = editLists { lists -> lists.filterNot { it.id == id } }

    suspend fun addToList(listId: String, station: Station) = editLists { lists ->
        lists.map { l ->
            if (l.id == listId && l.stations.none { it.id == station.id }) l.copy(stations = l.stations + station) else l
        }
    }

    suspend fun removeFromList(listId: String, stationId: String) = editLists { lists ->
        lists.map { l -> if (l.id == listId) l.copy(stations = l.stations.filterNot { it.id == stationId }) else l }
    }

    suspend fun setAlarm(config: AlarmConfig) {
        store.edit { it[ALARM] = encode(config, AlarmConfig.serializer()) }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val s = transform(readSettings(p))
            p[USER_NAME] = s.userName
            p[EQ_PRESET] = s.eqPreset
            p[AUTO_RECONNECT] = s.autoReconnect
            p[PAUSE_ON_DISCONNECT] = s.pauseOnDisconnect
            p[HIDE_BROKEN] = s.hideBroken
            p[SLEEP_FADE] = s.sleepFade
        }
    }

    /** Busca una emisora guardada por su id (lo usa Android Auto). */
    suspend fun findStation(id: String): Station? =
        (favorites.first() + recents.first() + lists.first().flatMap { it.stations } + listOfNotNull(alarm.first().station))
            .firstOrNull { it.id == id }

    private suspend fun editLists(transform: (List<StationList>) -> List<StationList>) {
        store.edit { p -> p[LISTS] = encode(transform(decode(p[LISTS], listsSer).orEmpty()), listsSer) }
    }

    private fun readSettings(p: Preferences) = AppSettings(
        userName = p[USER_NAME] ?: "",
        autoReconnect = p[AUTO_RECONNECT] ?: true,
        pauseOnDisconnect = p[PAUSE_ON_DISCONNECT] ?: true,
        hideBroken = p[HIDE_BROKEN] ?: true,
        sleepFade = p[SLEEP_FADE] ?: true,
        eqPreset = p[EQ_PRESET] ?: "normal",
    )

    private fun <T> decode(raw: String?, serializer: KSerializer<T>): T? =
        raw?.let { runCatching { AntenaJson.decodeFromString(serializer, it) }.getOrNull() }

    private fun <T> encode(value: T, serializer: KSerializer<T>): String =
        AntenaJson.encodeToString(serializer, value)
}
