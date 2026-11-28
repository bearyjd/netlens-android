package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** A null packet count means continuous Ping. */
data class PingTargetOptions(val host: String, val packetCount: Int?)

data class SavedPingTarget(val id: String, val name: String, val options: PingTargetOptions)

@Singleton
class SavedPingTargetRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val targets: Flow<List<SavedPingTarget>> = dataStore.data.map { prefs ->
        prefs[IDS].orEmpty().map { id ->
            val count = checkNotNull(prefs[countKey(id)])
            SavedPingTarget(
                id = id,
                name = checkNotNull(prefs[nameKey(id)]),
                options = PingTargetOptions(checkNotNull(prefs[hostKey(id)]), count.takeUnless { it == CONTINUOUS }),
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { target: SavedPingTarget -> target.name }
            .thenBy { it.id })
    }

    suspend fun save(target: SavedPingTarget) {
        dataStore.edit { prefs ->
            val ids = prefs[IDS].orEmpty()
            if (target.id !in ids && target.id !in prefs[REMOVED_IDS].orEmpty()) {
                prefs[nameKey(target.id)] = target.name
                prefs[hostKey(target.id)] = target.options.host
                prefs[countKey(target.id)] = target.options.packetCount ?: CONTINUOUS
                prefs[IDS] = ids + target.id
            }
        }
    }

    suspend fun remove(id: String) {
        dataStore.edit { prefs ->
            val ids = prefs[IDS].orEmpty()
            if (id in ids) {
                prefs.remove(nameKey(id))
                prefs.remove(hostKey(id))
                prefs.remove(countKey(id))
                prefs[IDS] = ids - id
                // Retain only the opaque ID so a delayed save retry cannot resurrect this item.
                prefs[REMOVED_IDS] = prefs[REMOVED_IDS].orEmpty() + id
            }
        }
    }

    private companion object {
        const val CONTINUOUS = 0
        val IDS = stringSetPreferencesKey("saved_ping_target_ids")
        val REMOVED_IDS = stringSetPreferencesKey("removed_ping_target_ids")
        fun nameKey(id: String) = stringPreferencesKey("saved_ping_target_${id}_name")
        fun hostKey(id: String) = stringPreferencesKey("saved_ping_target_${id}_host")
        fun countKey(id: String) = intPreferencesKey("saved_ping_target_${id}_count")
    }
}
