package com.ventouxlabs.netlens.feature.speedtest

import app.cash.turbine.test
import app.cash.turbine.TurbineTestContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.core.data.dao.SpeedTestHistoryDao
import com.ventouxlabs.netlens.core.data.model.SpeedTestHistoryEntry
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.feature.speedtest.engine.SpeedTestEngine
import com.ventouxlabs.netlens.feature.speedtest.engine.SpeedTestEngine.Companion.MEASURE_WINDOW_MS
import com.ventouxlabs.netlens.feature.speedtest.model.SpeedProgress
import com.ventouxlabs.netlens.feature.speedtest.model.SpeedTestPhase
import com.ventouxlabs.netlens.feature.speedtest.model.SpeedTestUiState
import com.ventouxlabs.netlens.feature.speedtest.network.MeteredNetworkChecker

@OptIn(ExperimentalCoroutinesApi::class)
class SpeedTestViewModelTest {

    private lateinit var fakeEngine: FakeSpeedTestEngine
    private lateinit var fakeHistoryDao: FakeSpeedTestHistoryDao
    private lateinit var fakeMeteredNetworkChecker: FakeMeteredNetworkChecker
    private lateinit var viewModel: SpeedTestViewModel
    private lateinit var detector: FakeProbeInterceptionDetector

    private class FakeSpeedTestEngine : SpeedTestEngine {
        var latencyResult: Long = 25L
        var latencyError: Throwable? = null
        var latencyRunsOnIo: Boolean = false
        var latencyCalls: Int = 0
        var downloadProgress: List<SpeedProgress> = listOf(
            SpeedProgress(
                bytesTransferred = 25_000_000L,
                elapsedMs = 1000L,
                speedMbps = 200f,
                phase = SpeedTestPhase.DOWNLOAD,
            ),
        )
        var downloadError: Throwable? = null
        var uploadProgress: List<SpeedProgress> = listOf(
            SpeedProgress(
                bytesTransferred = 10_000_000L,
                elapsedMs = 1000L,
                speedMbps = 80f,
                phase = SpeedTestPhase.UPLOAD,
            ),
        )
        var uploadError: Throwable? = null

        override fun measureDownload(): Flow<SpeedProgress> {
            downloadError?.let { return flow { throw it } }
            return flowOf(*downloadProgress.toTypedArray())
        }

        override fun measureUpload(): Flow<SpeedProgress> {
            uploadError?.let { return flow { throw it } }
            return flowOf(*uploadProgress.toTypedArray())
        }

        override suspend fun measureLatency(): Long {
            latencyCalls++
            latencyError?.let { throw it }
            if (latencyRunsOnIo) {
                return withContext(Dispatchers.IO) {
                    Thread.sleep(30)
                    latencyResult
                }
            }
            return latencyResult
        }
    }

    private class FakeSpeedTestHistoryDao : SpeedTestHistoryDao {
        val inserted = mutableListOf<SpeedTestHistoryEntry>()

        override fun getRecent(limit: Int): Flow<List<SpeedTestHistoryEntry>> = flowOf(emptyList())
        override fun search(query: String, limit: Int): Flow<List<SpeedTestHistoryEntry>> = flowOf(emptyList())
        override suspend fun getById(id: Long): SpeedTestHistoryEntry? = null
        override suspend fun insert(entry: SpeedTestHistoryEntry) { inserted.add(entry) }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    private class FakeMeteredNetworkChecker(var metered: Boolean = false) : MeteredNetworkChecker {
        override fun isMetered(): Boolean = metered
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeEngine = FakeSpeedTestEngine()
        fakeHistoryDao = FakeSpeedTestHistoryDao()
        fakeMeteredNetworkChecker = FakeMeteredNetworkChecker()
        detector = FakeProbeInterceptionDetector()
        viewModel = SpeedTestViewModel(fakeEngine, fakeHistoryDao, fakeMeteredNetworkChecker, detector)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is IDLE`() = runTest {
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(SpeedTestUiState(), state)
            assertEquals(SpeedTestPhase.IDLE, state.phase)
            assertFalse(state.isRunning)
            assertNull(state.error)
            assertEquals(0f, state.downloadMbps)
            assertEquals(0f, state.uploadMbps)
            assertNull(state.latencyMs)
        }
    }

    @Test
    fun `startTest transitions through phases to COMPLETE`() = runTest {
        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val finalState = awaitStateWhere { it.phase == SpeedTestPhase.COMPLETE }
            assertEquals(SpeedTestPhase.COMPLETE, finalState.phase)
            assertFalse(finalState.isRunning)
            assertEquals(25L, finalState.latencyMs)
            assertEquals(200f, finalState.downloadMbps)
            assertEquals(80f, finalState.uploadMbps)
            assertNull(finalState.error)
        }
    }

    @Test
    fun `startTest waits for completion while latency runs on IO`() = runTest {
        fakeEngine.latencyRunsOnIo = true

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val finalState = awaitStateWhere { it.phase == SpeedTestPhase.COMPLETE }
            assertEquals(SpeedTestPhase.COMPLETE, finalState.phase)
        }
    }

    @Test
    fun `startTest saves to history on completion`() = runTest {
        viewModel.startTest()

        assertEquals(1, fakeHistoryDao.inserted.size)
        val entry = fakeHistoryDao.inserted[0]
        assertEquals(200f, entry.downloadMbps)
        assertEquals(80f, entry.uploadMbps)
        assertEquals(25L, entry.latencyMs)
        assertEquals("Cloudflare", entry.serverName)
    }

    @Test
    fun `latency error shows error and stops`() = runTest {
        fakeEngine.latencyError = RuntimeException("Connection refused")

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val finalState = awaitStateWhere { !it.isRunning && it.error != null }
            assertFalse(finalState.isRunning)
            assertEquals("Connection refused", finalState.error)
        }
    }

    @Test
    fun `download error shows error and stops`() = runTest {
        fakeEngine.downloadError = RuntimeException("Download timeout")

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val finalState = awaitStateWhere { !it.isRunning && it.error != null }
            assertFalse(finalState.isRunning)
            assertEquals("Download timeout", finalState.error)
        }
    }

    @Test
    fun `upload error shows error and stops`() = runTest {
        fakeEngine.uploadError = RuntimeException("Upload failed")

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val finalState = awaitStateWhere { !it.isRunning && it.error != null }
            assertFalse(finalState.isRunning)
            assertEquals("Upload failed", finalState.error)
        }
    }

    @Test
    fun `cancelTest stops running test`() = runTest {
        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()
            viewModel.cancelTest()

            val finalState = expectMostRecentItem()
            assertFalse(finalState.isRunning)
        }
    }

    @Test
    fun `buildExportText formats results correctly`() = runTest {
        viewModel.startTest()

        val text = viewModel.buildExportText("no latency")
        assertTrue(text.contains("Speed Test Results:"))
        assertTrue(text.contains("Download: 200.0 Mbps"))
        assertTrue(text.contains("Upload: 80.0 Mbps"))
        assertTrue(text.contains("Latency: 25 ms"))
    }

    @Test
    fun `under a VPN that answers connections latency is not measured but throughput is`() = runTest {
        detector.intercepted = true

        viewModel.startTest()

        val state = viewModel.state.value
        assertEquals(SpeedTestPhase.COMPLETE, state.phase)
        assertTrue(state.vpnAnswering)
        assertNull(state.latencyMs)
        assertEquals(0, fakeEngine.latencyCalls)
        assertEquals(200f, state.downloadMbps)
        assertEquals(80f, state.uploadMbps)
    }

    @Test
    fun `a run without latency is saved and exported as such`() = runTest {
        detector.intercepted = true

        viewModel.startTest()

        val entry = fakeHistoryDao.inserted.single()
        assertEquals(SpeedTestHistoryEntry.LATENCY_UNAVAILABLE_MS, entry.latencyMs)
        assertEquals(200f, entry.downloadMbps)
        val text = viewModel.buildExportText("no latency")
        assertTrue(text.contains("no latency"), text)
        assertFalse(text.contains(" ms"), text)
    }

    @Test
    fun `the latency host is checked once per run`() = runTest {
        viewModel.startTest()

        assertEquals(listOf(SpeedTestEngine.LATENCY_HOST), detector.checkedHosts)
        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(1, fakeEngine.latencyCalls)
    }

    @Test
    fun `a new run after the VPN is gone measures latency again`() = runTest {
        detector.intercepted = true
        viewModel.startTest()

        detector.intercepted = false
        viewModel.startTest()

        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(25L, viewModel.state.value.latencyMs)
    }

    @Test
    fun `does not save history when no results`() = runTest {
        fakeEngine.latencyError = RuntimeException("fail")

        viewModel.startTest()

        assertTrue(fakeHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `multiple download progress updates reflect latest speed`() = runTest {
        fakeEngine.downloadProgress = listOf(
            SpeedProgress(
                bytesTransferred = 5_000_000L,
                elapsedMs = 500L,
                speedMbps = 80f,
                phase = SpeedTestPhase.DOWNLOAD,
            ),
            SpeedProgress(
                bytesTransferred = 15_000_000L,
                elapsedMs = 1000L,
                speedMbps = 120f,
                phase = SpeedTestPhase.DOWNLOAD,
            ),
            SpeedProgress(
                bytesTransferred = 25_000_000L,
                elapsedMs = 1500L,
                speedMbps = 133f,
                phase = SpeedTestPhase.DOWNLOAD,
            ),
        )

        viewModel.state.test {
            awaitItem()
            viewModel.startTest()
            val finalState = awaitStateWhere { it.phase == SpeedTestPhase.COMPLETE }
            assertEquals(133f, finalState.downloadMbps)
        }
    }

    // The ViewModel collapses every intermediate StateFlow update into the final value under
    // UnconfinedTestDispatcher when the fake engine's flow never suspends. That makes it impossible to
    // observe a genuine mid-window progress emission through the full startTest() pipeline, so the
    // elapsed-time-to-progress math (H1: time-bounded, not byte-bounded, progress) is verified
    // directly against the pure function the ViewModel calls on every progress emission.
    @Test
    fun `windowProgress computes elapsed fraction of the measurement window`() {
        assertEquals(0f, SpeedTestViewModel.windowProgress(0L))
        assertEquals(0.5f, SpeedTestViewModel.windowProgress(MEASURE_WINDOW_MS / 2))
        assertEquals(1f, SpeedTestViewModel.windowProgress(MEASURE_WINDOW_MS))
    }

    @Test
    fun `windowProgress is independent of bytes transferred and clamps beyond the window`() {
        // A fast link moves far more than any old byte-based target inside the window; the fix
        // must track how much of MEASURE_WINDOW_MS has elapsed, not how many bytes moved, and
        // must never report more than 100% even if elapsed slightly overruns the window.
        assertEquals(1f, SpeedTestViewModel.windowProgress(MEASURE_WINDOW_MS + 500L))
        assertEquals(0f, SpeedTestViewModel.windowProgress(-100L))
    }

    @Test
    fun `startTest on metered network shows warning and does not start engine`() = runTest {
        fakeMeteredNetworkChecker.metered = true

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val warningState = expectMostRecentItem()
            assertTrue(warningState.showMeteredWarning)
            assertEquals(SpeedTestPhase.IDLE, warningState.phase)
            assertFalse(warningState.isRunning)
        }
        assertTrue(fakeHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `confirmMeteredAndStart clears warning and starts test`() = runTest {
        fakeMeteredNetworkChecker.metered = true

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()
            assertTrue(expectMostRecentItem().showMeteredWarning)

            viewModel.confirmMeteredAndStart()

            val finalState = awaitStateWhere { it.phase == SpeedTestPhase.COMPLETE }
            assertFalse(finalState.showMeteredWarning)
            assertEquals(SpeedTestPhase.COMPLETE, finalState.phase)
            assertFalse(finalState.isRunning)
        }
    }

    @Test
    fun `confirmed metered warning does not re-prompt within the session`() = runTest {
        fakeMeteredNetworkChecker.metered = true

        viewModel.confirmMeteredAndStart()
        assertEquals(1, fakeHistoryDao.inserted.size)

        viewModel.state.test {
            val stateBeforeSecondStart = awaitItem()
            assertFalse(stateBeforeSecondStart.showMeteredWarning)

            viewModel.startTest()

            val finalState = awaitStateWhere { it.phase == SpeedTestPhase.COMPLETE }
            assertFalse(finalState.showMeteredWarning)
            assertEquals(SpeedTestPhase.COMPLETE, finalState.phase)
        }
        assertEquals(2, fakeHistoryDao.inserted.size)
    }

    @Test
    fun `dismissMeteredWarning clears the flag without starting`() = runTest {
        fakeMeteredNetworkChecker.metered = true

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()
            assertTrue(expectMostRecentItem().showMeteredWarning)

            viewModel.dismissMeteredWarning()

            val finalState = expectMostRecentItem()
            assertFalse(finalState.showMeteredWarning)
            assertFalse(finalState.isRunning)
        }
        assertTrue(fakeHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `startTest on non-metered network starts immediately with no warning`() = runTest {
        fakeMeteredNetworkChecker.metered = false

        viewModel.state.test {
            awaitItem() // initial IDLE

            viewModel.startTest()

            val finalState = awaitStateWhere {
                !it.showMeteredWarning && it.phase == SpeedTestPhase.COMPLETE
            }
            assertFalse(finalState.showMeteredWarning)
            assertEquals(SpeedTestPhase.COMPLETE, finalState.phase)
            assertFalse(finalState.isRunning)
        }
    }
}

/** Awaits the first emitted speed-test state satisfying [predicate]. */
private suspend fun TurbineTestContext<SpeedTestUiState>.awaitStateWhere(
    predicate: (SpeedTestUiState) -> Boolean,
): SpeedTestUiState {
    var item = awaitItem()
    while (!predicate(item)) item = awaitItem()
    return item
}
