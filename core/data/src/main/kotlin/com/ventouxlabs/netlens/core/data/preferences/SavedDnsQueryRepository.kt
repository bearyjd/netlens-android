package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class DnsQueryOptions(val domain: String, val recordTypes: Set<String>)
data class SavedDnsQuery(val id: String, val name: String, val options: DnsQueryOptions)

@Singleton
class SavedDnsQueryRepository @Inject constructor(store: DataStore<Preferences>) {
    private val transactions = SavedTargetTransactions(store, "dns")

    val queries = store.data.map { snapshot ->
        transactions.ids(snapshot).map { id ->
            SavedDnsQuery(
                id,
                checkNotNull(snapshot[nameKey(id)]),
                DnsQueryOptions(checkNotNull(snapshot[domainKey(id)]), checkNotNull(snapshot[typesKey(id)])),
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { query: SavedDnsQuery -> query.name }.thenBy { it.id })
    }

    suspend fun save(query: SavedDnsQuery) =
        transactions.save(query.id) { preferences ->
            preferences[nameKey(query.id)] = query.name
            preferences[domainKey(query.id)] = query.options.domain
            preferences[typesKey(query.id)] = query.options.recordTypes
        }

    suspend fun remove(id: String) =
        transactions.remove(id) { preferences ->
            preferences.remove(nameKey(id))
            preferences.remove(domainKey(id))
            preferences.remove(typesKey(id))
        }

    private fun nameKey(id: String) = stringPreferencesKey("saved_dns_target_${id}_name")
    private fun domainKey(id: String) = stringPreferencesKey("saved_dns_target_${id}_domain")
    private fun typesKey(id: String) = stringSetPreferencesKey("saved_dns_target_${id}_types")
}
