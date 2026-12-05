package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class SavedTracerouteTarget(val id: String, val name: String, val host: String)

@Singleton
class SavedTracerouteTargetRepository @Inject constructor(store: DataStore<Preferences>) {
    private val transactions = SavedTargetTransactions(store, "traceroute")

    val targets = store.data.map { snapshot ->
        transactions.ids(snapshot).map { id ->
            SavedTracerouteTarget(id, checkNotNull(snapshot[nameKey(id)]), checkNotNull(snapshot[hostKey(id)]))
        }.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { target: SavedTracerouteTarget -> target.name }
                .thenBy { it.id },
        )
    }

    suspend fun save(target: SavedTracerouteTarget) =
        transactions.save(target.id) { preferences ->
            preferences[nameKey(target.id)] = target.name
            preferences[hostKey(target.id)] = target.host
        }

    suspend fun remove(id: String) =
        transactions.remove(id) { preferences ->
            preferences.remove(nameKey(id))
            preferences.remove(hostKey(id))
        }

    private fun nameKey(id: String) = stringPreferencesKey("saved_traceroute_target_${id}_name")
    private fun hostKey(id: String) = stringPreferencesKey("saved_traceroute_target_${id}_host")
}
