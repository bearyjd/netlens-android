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

class SavedPingTargetRepositoryTest {
    @TempDir lateinit var directory: File

    private fun open(scope: CoroutineScope) = PreferenceDataStoreFactory.create(scope = scope) {
        directory.resolve("user_preferences.preferences_pb")
    }

    @Test
    fun `existing preferences start empty and both modes survive reopening the file`() = runTest {
        val firstJob = Job()
        val first = SavedPingTargetRepository(open(CoroutineScope(Dispatchers.IO + firstJob)))
        val fixed = SavedPingTarget("first", "Office \"east\"", PingTargetOptions("router.local", 16))
        val continuous = SavedPingTarget("second", "Uplink", PingTargetOptions("2001:db8::1", null))
        try {
            assertTrue(first.targets.first().isEmpty())
            first.save(fixed)
            first.save(continuous)
        } finally {
            firstJob.cancelAndJoin()
        }

        val reopened = SavedPingTargetRepository(open(backgroundScope))
        assertEquals(listOf(fixed, continuous), reopened.targets.first())
    }

    @Test
    fun `concurrent saves and an interrupted acknowledgement keep one copy per identity`() = runTest {
        val store = open(backgroundScope)
        val repository = SavedPingTargetRepository(store)
        val fixed = SavedPingTarget("first", "Office", PingTargetOptions("router.local", 8))
        val continuous = SavedPingTarget("second", "Office", PingTargetOptions("2001:db8::1", null))
        val interrupted = SavedPingTargetRepository(object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                store.updateData(transform)
                throw IOException("Save committed before the acknowledgement was lost")
            }
        })

        val firstSave = async { runCatching { interrupted.save(fixed) }.exceptionOrNull() }
        val otherSave = async { repository.save(continuous) }
        assertTrue(firstSave.await() is IOException)
        otherSave.await()
        repository.save(fixed)
        assertEquals(setOf(fixed, continuous), repository.targets.first().toSet())

        repository.remove(fixed.id)
        repository.remove(fixed.id)
        repository.save(fixed)
        assertEquals(listOf(continuous), repository.targets.first())
    }
}
