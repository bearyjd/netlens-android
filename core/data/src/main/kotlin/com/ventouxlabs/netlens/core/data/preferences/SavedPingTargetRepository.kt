package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** A null packet count means continuous Ping. */
data class PingTargetOptions(val host: String, val packetCount: Int?)

data class SavedPingTarget(val id: String, val name: String, val options: PingTargetOptions)

@Singleton
class SavedPingTargetRepository @Inject constructor(
    dataStore: DataStore<Preferences>,
) {
    private val transactions = SavedTargetTransactions(dataStore, "ping")

    val targets: Flow<List<SavedPingTarget>> = dataStore.data.map { prefs ->
        transactions.ids(prefs).map { id ->
            val count = checkNotNull(prefs[countKey(id)])
            SavedPingTarget(
                id = id,
                name = checkNotNull(prefs[nameKey(id)]),
                options = PingTargetOptions(checkNotNull(prefs[hostKey(id)]), count.takeUnless { it == CONTINUOUS }),
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { target: SavedPingTarget -> target.name }
            .thenBy { it.id })
    }

    suspend fun save(target: SavedPingTarget) =
        transactions.save(target.id) { prefs ->
            prefs[nameKey(target.id)] = target.name
            prefs[hostKey(target.id)] = target.options.host
            prefs[countKey(target.id)] = target.options.packetCount ?: CONTINUOUS
        }

    suspend fun remove(id: String) =
        transactions.remove(id) { prefs ->
            prefs.remove(nameKey(id))
            prefs.remove(hostKey(id))
            prefs.remove(countKey(id))
        }

    private companion object {
        const val CONTINUOUS = 0
        fun nameKey(id: String) = stringPreferencesKey("saved_ping_target_${id}_name")
        fun hostKey(id: String) = stringPreferencesKey("saved_ping_target_${id}_host")
        fun countKey(id: String) = intPreferencesKey("saved_ping_target_${id}_count")
    }
}
