package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class TlsTargetOptions(val host: String, val port: Int)

data class SavedTlsTarget(val id: String, val name: String, val options: TlsTargetOptions)

@Singleton
class SavedTlsTargetRepository @Inject constructor(store: DataStore<Preferences>) {
    private val transactions = SavedTargetTransactions(store, "tls")

    val targets = store.data.map { snapshot ->
        transactions.ids(snapshot).map { id ->
            SavedTlsTarget(
                id,
                checkNotNull(snapshot[nameKey(id)]),
                TlsTargetOptions(checkNotNull(snapshot[hostKey(id)]), checkNotNull(snapshot[portKey(id)])),
            )
        }.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { target: SavedTlsTarget -> target.name }.thenBy { it.id },
        )
    }

    suspend fun save(target: SavedTlsTarget) =
        transactions.save(target.id) { preferences ->
            preferences[nameKey(target.id)] = target.name
            preferences[hostKey(target.id)] = target.options.host
            preferences[portKey(target.id)] = target.options.port
        }

    suspend fun remove(id: String) =
        transactions.remove(id) { preferences ->
            preferences.remove(nameKey(id))
            preferences.remove(hostKey(id))
            preferences.remove(portKey(id))
        }

    private fun nameKey(id: String) = stringPreferencesKey("saved_tls_target_${id}_name")
    private fun hostKey(id: String) = stringPreferencesKey("saved_tls_target_${id}_host")
    private fun portKey(id: String) = intPreferencesKey("saved_tls_target_${id}_port")
}
