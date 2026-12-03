package com.calin.antenamundo.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Emisoras con ubicación para el globo. Se descargan una vez y se guardan en el teléfono
 * por 3 días, así el globo abre al instante y no gasta datos cada vez.
 */
object GeoStations {
    private const val FILE = "globe_stations.json"
    private const val MAX_AGE_MS = 3L * 24 * 60 * 60 * 1000
    private const val LIMIT = 2500

    private val mutex = Mutex()
    @Volatile
    private var memory: List<Station>? = null

    suspend fun load(context: Context, api: RadioApi): List<Station> = mutex.withLock {
        memory?.let { return@withLock it }
        val file = File(context.filesDir, FILE)
        val serializer = ListSerializer(Station.serializer())
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS
        val fromDisk = if (file.exists()) {
            withContext(Dispatchers.IO) {
                runCatching { AntenaJson.decodeFromString(serializer, file.readText()) }.getOrNull()
            }
        } else {
            null
        }
        if (fresh && !fromDisk.isNullOrEmpty()) {
            memory = fromDisk
            return@withLock fromDisk
        }
        val downloaded = runCatching {
            api.search(StationQuery(hasGeo = true, limit = LIMIT))
                .filter { it.geoLat != null && it.geoLong != null }
        }.getOrNull()
        val result = when {
            !downloaded.isNullOrEmpty() -> {
                withContext(Dispatchers.IO) {
                    runCatching { file.writeText(AntenaJson.encodeToString(serializer, downloaded)) }
                }
                downloaded
            }
            !fromDisk.isNullOrEmpty() -> fromDisk
            else -> emptyList()
        }
        if (result.isNotEmpty()) memory = result
        result
    }
}
