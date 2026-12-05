package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

class SavedTracerouteTargetRepositoryTest {
    @TempDir lateinit var directory: File

    private fun open(scope: CoroutineScope) = PreferenceDataStoreFactory.create(scope = scope) {
        directory.resolve("user_preferences.preferences_pb")
    }

    @Test
    fun `existing preferences start empty and hosts survive reopening the file`() = runTest {
        val firstJob = Job()
        val first = SavedTracerouteTargetRepository(open(CoroutineScope(Dispatchers.IO + firstJob)))
        val office = SavedTracerouteTarget("first", "Office \"east\"", "router.local")
        val uplink = SavedTracerouteTarget("second", "Uplink", "example.org")
        try {
            assertTrue(first.targets.first().isEmpty())
            first.save(office)
            first.save(uplink)
        } finally {
            firstJob.cancelAndJoin()
        }

        val reopened = SavedTracerouteTargetRepository(open(backgroundScope))
        assertEquals(listOf(office, uplink), reopened.targets.first())
    }

    @Test
    fun `concurrent saves and an interrupted acknowledgement keep one copy per identity`() = runTest {
        val store = open(backgroundScope)
        val repository = SavedTracerouteTargetRepository(store)
        val office = SavedTracerouteTarget("first", "Office", "router.local")
        val uplink = SavedTracerouteTarget("second", "Office", "example.org")
        val interrupted = SavedTracerouteTargetRepository(object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                store.updateData(transform)
                throw IOException("Save committed before the acknowledgement was lost")
            }
        })

        val firstSave = async { runCatching { interrupted.save(office) }.exceptionOrNull() }
        val otherSave = async { repository.save(uplink) }
        assertTrue(firstSave.await() is IOException)
        otherSave.await()
        repository.save(office)
        assertEquals(setOf(office, uplink), repository.targets.first().toSet())

        repository.remove(office.id)
        repository.remove(office.id)
        repository.save(office)
        assertEquals(listOf(uplink), repository.targets.first())
    }
}
