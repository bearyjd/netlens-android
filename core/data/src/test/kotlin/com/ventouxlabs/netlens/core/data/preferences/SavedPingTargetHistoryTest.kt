package com.ventouxlabs.netlens.core.data.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.NetLensDatabase
import com.ventouxlabs.netlens.core.data.model.PingHistoryEntry
import com.ventouxlabs.netlens.core.data.model.DnsHistoryEntry
import com.ventouxlabs.netlens.core.data.repository.HistoryRepositoryImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedPingTargetHistoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun `history retention and clear all preserve saved targets and removal preserves history`() = runBlocking {
        val scopeJob = Job()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + scopeJob)) {
            temporaryFolder.root.resolve("user_preferences.preferences_pb")
        }
        val queries = SavedDnsQueryRepository(store)
        val savedDns = SavedDnsQuery("router", "Router lookup", DnsQueryOptions("router.local", setOf("A", "AAAA")))
        val targets = SavedPingTargetRepository(store)
        val saved = SavedPingTarget("router", "Office", PingTargetOptions("router.local", 8))
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NetLensDatabase::class.java,
        ).build()
        try {
            val ping = database.pingHistoryDao()
            val history = HistoryRepositoryImpl(
                database, ping, database.lanScanHistoryDao(), database.portScanHistoryDao(),
                database.dnsHistoryDao(), database.whoisHistoryDao(), database.ipInfoHistoryDao(),
                database.tracerouteHistoryDao(), database.tlsHistoryDao(), database.httpTesterHistoryDao(),
                database.mdnsHistoryDao(), database.wolHistoryDao(), database.speedTestHistoryDao(),
                database.lanThroughputHistoryDao(),
            )
            val result = PingHistoryEntry(
                host = saved.options.host, sentCount = 8, receivedCount = 8,
                minMs = 4f, avgMs = 4f, maxMs = 4f,
            )
            ping.insert(result)
            ping.insert(result.copy(timestamp = 1L))
            val dns = database.dnsHistoryDao()
            dns.insert(DnsHistoryEntry(query = "router.local", recordType = "A", resultsJson = "[]", timestamp = 1L))
            queries.save(savedDns)
            targets.save(saved)
            val removable = saved.copy(id = "second")
            targets.save(removable)
            targets.remove(removable.id)
            assertEquals(2, ping.getRecent().first().size)

            history.clearOlderThan(days = 90)
            assertEquals(1, ping.getRecent().first().size)
            assertEquals(listOf(saved), targets.targets.first())
            assertEquals(listOf(savedDns), queries.queries.first())
            assertTrue(dns.getRecent().first().isEmpty())

            history.clearAll()
            assertTrue(ping.getRecent().first().isEmpty())
            assertEquals(listOf(saved), targets.targets.first())
            assertEquals(listOf(savedDns), queries.queries.first())
            assertTrue(dns.getRecent().first().isEmpty())
        } finally {
            database.close()
            scopeJob.cancelAndJoin()
        }
    }
}
