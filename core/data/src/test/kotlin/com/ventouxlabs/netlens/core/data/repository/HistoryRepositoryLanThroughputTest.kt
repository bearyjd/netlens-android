package com.ventouxlabs.netlens.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.NetLensDatabase
import com.ventouxlabs.netlens.core.data.model.HistoryDetailData
import com.ventouxlabs.netlens.core.data.model.LanThroughputHistoryEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Real-Room tests: LAN throughput runs join combined History, search, Clear All and retention. */
@RunWith(RobolectricTestRunner::class)
class HistoryRepositoryLanThroughputTest {

    private lateinit var db: NetLensDatabase
    private lateinit var repo: HistoryRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            NetLensDatabase::class.java,
        ).allowMainThreadQueries().build()
        repo = HistoryRepositoryImpl(
            database = db,
            pingDao = db.pingHistoryDao(),
            lanScanDao = db.lanScanHistoryDao(),
            portScanDao = db.portScanHistoryDao(),
            dnsDao = db.dnsHistoryDao(),
            whoisDao = db.whoisHistoryDao(),
            ipInfoDao = db.ipInfoHistoryDao(),
            tracerouteDao = db.tracerouteHistoryDao(),
            tlsDao = db.tlsHistoryDao(),
            httpTesterDao = db.httpTesterHistoryDao(),
            mdnsDao = db.mdnsHistoryDao(),
            wolHistoryDao = db.wolHistoryDao(),
            speedTestDao = db.speedTestHistoryDao(),
            lanThroughputDao = db.lanThroughputHistoryDao(),
        )
    }

    @After
    fun tearDown() = db.close()

    private fun entry(timestamp: Long, host: String = "192.168.1.50") = LanThroughputHistoryEntry(
        timestamp = timestamp,
        host = host,
        port = 5201,
        direction = LanThroughputHistoryEntry.DIRECTION_UPLOAD,
        requestedSeconds = 5,
        measuredSeconds = 5.04,
        bytes = 117_964_800,
        megabitsPerSecond = 187.3,
    )

    private suspend fun count() = db.lanThroughputHistoryDao().getRecent(100).first().size

    @Test
    fun `a saved run round trips every field`() = runBlocking {
        val saved = entry(1_000L).copy(direction = LanThroughputHistoryEntry.DIRECTION_DOWNLOAD, port = 5999)
        db.lanThroughputHistoryDao().insert(saved)
        val read = db.lanThroughputHistoryDao().getRecent(1).first().single()
        assertEquals(saved.copy(id = read.id), read)
    }

    @Test
    fun `clearAll deletes throughput records`() = runBlocking {
        db.lanThroughputHistoryDao().insert(entry(System.currentTimeMillis()))
        repo.clearAll()
        assertEquals(0, count())
    }

    @Test
    fun `clearOlderThan deletes only old throughput records`() = runBlocking {
        val now = System.currentTimeMillis()
        db.lanThroughputHistoryDao().insert(entry(now - 40L * 24 * 60 * 60 * 1000))
        db.lanThroughputHistoryDao().insert(entry(now))
        repo.clearOlderThan(30)
        assertEquals(1, count())
    }

    @Test
    fun `allRecent includes throughput runs newest first`() = runBlocking {
        db.lanThroughputHistoryDao().insert(entry(1_000L, host = "192.168.1.10"))
        db.lanThroughputHistoryDao().insert(entry(2_000L, host = "192.168.1.20"))
        assertEquals(listOf("192.168.1.20", "192.168.1.10"), repo.allRecent(50).first().lanThroughputs.map { it.host })
    }

    @Test
    fun `searchAll matches throughput runs by host`() = runBlocking {
        db.lanThroughputHistoryDao().insert(entry(1_000L, host = "192.168.1.50"))
        assertEquals(1, repo.searchAll("1.50").first().lanThroughputs.size)
        assertTrue(repo.searchAll("10.9").first().lanThroughputs.isEmpty())
    }

    @Test
    fun `getEntry LanThroughput returns detail or null`() = runBlocking {
        db.lanThroughputHistoryDao().insert(entry(System.currentTimeMillis()))
        val id = db.lanThroughputHistoryDao().getRecent(1).first().single().id
        assertTrue(repo.getEntry("LanThroughput", id) is HistoryDetailData.LanThroughput)
        assertNull(repo.getEntry("LanThroughput", id + 1000))
    }

    @Test
    fun `deleteById removes one run`() = runBlocking {
        db.lanThroughputHistoryDao().insert(entry(1_000L))
        db.lanThroughputHistoryDao().insert(entry(2_000L))
        val newest = db.lanThroughputHistoryDao().getRecent(1).first().single()
        db.lanThroughputHistoryDao().deleteById(newest.id)
        assertEquals(listOf(1_000L), db.lanThroughputHistoryDao().getRecent(10).first().map { it.timestamp })
    }
}
