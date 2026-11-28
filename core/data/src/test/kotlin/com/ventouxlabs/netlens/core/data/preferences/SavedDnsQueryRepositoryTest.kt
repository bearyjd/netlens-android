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

class SavedDnsQueryRepositoryTest {
    @TempDir lateinit var directory: File

    private fun open(scope: CoroutineScope) = PreferenceDataStoreFactory.create(scope = scope) {
        directory.resolve("user_preferences.preferences_pb")
    }

    @Test
    fun `existing preferences start empty and record type sets survive reopening the file`() = runTest {
        val firstJob = Job()
        val first = SavedDnsQueryRepository(open(CoroutineScope(Dispatchers.IO + firstJob)))
        val office = SavedDnsQuery("first", "Office \"east\"", DnsQueryOptions("router.local", setOf("A", "TXT")))
        val uplink = SavedDnsQuery("second", "Uplink", DnsQueryOptions("example.org", setOf("AAAA")))
        try {
            assertTrue(first.queries.first().isEmpty())
            first.save(office)
            first.save(uplink)
        } finally {
            firstJob.cancelAndJoin()
        }

        val reopened = SavedDnsQueryRepository(open(backgroundScope))
        assertEquals(listOf(office, uplink), reopened.queries.first())
    }

    @Test
    fun `concurrent saves and an interrupted acknowledgement keep one copy per identity`() = runTest {
        val store = open(backgroundScope)
        val repository = SavedDnsQueryRepository(store)
        val office = SavedDnsQuery("first", "Office", DnsQueryOptions("router.local", setOf("A", "MX")))
        val uplink = SavedDnsQuery("second", "Office", DnsQueryOptions("example.org", setOf("AAAA")))
        val interrupted = SavedDnsQueryRepository(object : DataStore<Preferences> by store {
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
        assertEquals(setOf(office, uplink), repository.queries.first().toSet())

        repository.remove(office.id)
        repository.remove(office.id)
        repository.save(office)
        assertEquals(listOf(uplink), repository.queries.first())
    }
}
