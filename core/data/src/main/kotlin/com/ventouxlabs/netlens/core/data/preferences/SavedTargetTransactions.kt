package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey

/** Atomic writes for immutable, independently named diagnostic targets. */
internal class SavedTargetTransactions(
    private val store: DataStore<Preferences>,
    tool: String,
) {
    private val ids = stringSetPreferencesKey("saved_${tool}_target_ids")
    private val removedIds = stringSetPreferencesKey("removed_${tool}_target_ids")

    fun ids(snapshot: Preferences) = snapshot[ids].orEmpty()

    suspend fun save(id: String, write: (MutablePreferences) -> Unit) {
        store.edit { preferences ->
            val current = ids(preferences)
            if (id !in current && id !in preferences[removedIds].orEmpty()) {
                write(preferences)
                preferences[ids] = current + id
            }
        }
    }

    suspend fun remove(id: String, erase: (MutablePreferences) -> Unit) {
        store.edit { preferences ->
            val current = ids(preferences)
            if (id in current) {
                erase(preferences)
                preferences[ids] = current - id
                // Only the opaque ID survives removal. An old save retry cannot resurrect it.
                preferences[removedIds] = preferences[removedIds].orEmpty() + id
            }
        }
    }
}
