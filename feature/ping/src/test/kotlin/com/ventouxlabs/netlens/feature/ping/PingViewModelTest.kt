package com.ventouxlabs.netlens.feature.ping

import com.ventouxlabs.netlens.core.network.IpVersion
import kotlinx.coroutines.CompletableDeferred
import com.ventouxlabs.netlens.core.network.UNUSED_IPV4_HOSTS
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import java.io.IOException
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import app.cash.turbine.TurbineTestContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.ventouxlabs.netlens.core.data.dao.PingHistoryDao
import com.ventouxlabs.netlens.core.data.model.PingHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.PingTargetOptions
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.ping.engine.FakePinger
import com.ventouxlabs.netlens.feature.ping.engine.PingerImpl
import com.ventouxlabs.netlens.feature.ping.model.PingMode
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import com.ventouxlabs.netlens.feature.ping.model.PingUiState
import com.ventouxlabs.netlens.feature.ping.service.PingServiceController

@OptIn(ExperimentalCoroutinesApi::class)
class PingViewModelTest {

    private lateinit var fakePinger: FakePinger
    private lateinit var viewModel: PingViewModel
    private lateinit var fakePingHistoryDao: FakePingHistoryDao
    private lateinit var fakeServiceController: FakePingServiceController
    private val interception = FakeProbeInterceptionDetector()
    private val localAccess = FakeLocalNetworkAccess()
    private val localTargets = testLocalTargetAccess(localAccess, interception, NAMES)

    private class FakePingHistoryDao : PingHistoryDao {
        val inserted = mutableListOf<PingHistoryEntry>()
        override fun getRecent(limit: Int): Flow<List<PingHistoryEntry>> = flowOf(emptyList())
        override fun search(query: String, limit: Int): Flow<List<PingHistoryEntry>> = flowOf(emptyList())
        override suspend fun getById(id: Long): PingHistoryEntry? = null
        override suspend fun insert(entry: PingHistoryEntry) { inserted.add(entry) }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    private class FakePingServiceController : PingServiceController {
        private val _stopRequested = MutableStateFlow(false)
        override val stopRequested: StateFlow<Boolean> = _stopRequested
        var startCalled = false
        var stopCalled = false
        var lastNotificationSent = 0
        var lastNotificationLoss = -1f
        var lastNotificationVpnAnswered = false
        var lastNotificationPaused = false
        var notificationUpdates = 0
        /** Whether a notification was posted while no service owned it, which would leave it stuck. */
        var updatedWhileStopped = false
        private var running = false
        var startFailure: RuntimeException? = null
        override fun start(host: String) {
            startFailure?.let { throw it }
            startCalled = true
            running = true
        }
        override fun stop() {
            stopCalled = true
            running = false
        }
        override fun requestStop() { _stopRequested.value = true }
        override fun updateNotification(host: String, sent: Int, lossPercent: Float, vpnAnswered: Boolean, paused: Boolean) {
            lastNotificationPaused = paused
            if (!running) updatedWhileStopped = true
            notificationUpdates++
            lastNotificationSent = sent
            lastNotificationLoss = lossPercent
            lastNotificationVpnAnswered = vpnAnswered
        }
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakePinger = FakePinger()
        fakePingHistoryDao = FakePingHistoryDao()
        fakeServiceController = FakePingServiceController()
        viewModel = PingViewModel(fakePinger, fakePingHistoryDao, fakeServiceController, SavedStateHandle(), interception, localTargets)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a run uses the chosen IP version, and an opened target goes back to Automatic`() = runTest {
        viewModel.onIpVersionChanged(IpVersion.IPV6)
        viewModel.startPing("example.com", 4)
        assertTrue(viewModel.buildExportText("").contains("IP version: IPv6"))
        viewModel.runFixed("example.com", 4)

        val runs = fakePinger.hosts.zip(fakePinger.versions).filter { it.first == "example.com" }
        assertEquals(listOf(IpVersion.IPV6, IpVersion.AUTOMATIC), runs.map { it.second })
        assertFalse(viewModel.buildExportText("").contains("IP version"))
    }

    @Test
    fun `a name without an address of the chosen version is not pinged`() = runTest {
        fakePinger.lacking = setOf("example.com")
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        viewModel.onIpVersionChanged(IpVersion.IPV6)

        viewModel.startPing("example.com", 4)

        val state = viewModel.state.value
        assertFalse(state.isPinging)
        assertEquals(UiText.Resource(com.ventouxlabs.netlens.core.ui.R.string.ip_version_no_ipv6), state.error)
        assertTrue(fakePinger.hosts.isEmpty())
    }

    @Test
    fun `automatic ping only starts a bounded fixed run`() = runTest {
        assertFalse(viewModel.runFixed("router.local", 0))
        assertFalse(viewModel.runFixed("router.local", Int.MAX_VALUE))
        assertFalse(viewModel.runFixed("router.local/path", 4))
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        assertTrue(viewModel.runFixed("router.local", 8))
        testScheduler.runCurrent()
        assertEquals(PingTargetOptions("router.local", 8), viewModel.state.value.resultTarget)
    }

    @Test
    fun `initial state has defaults`() = runTest {
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(PingUiState(), state)
            assertEquals("", state.host)
            assertEquals(emptyList<PingResult>(), state.results)
            assertNull(state.summary)
            assertFalse(state.isPinging)
            assertNull(state.error)
            assertEquals(PingMode.FIXED, state.mode)
        }
    }

    @Test
    fun `the result target keeps the original host mode and count after edits`() = runTest {
        viewModel.onHostChange("router.local")
        viewModel.onCountChanged(8)
        viewModel.startPing("router.local", 8)
        testScheduler.runCurrent()
        assertFalse(viewModel.state.value.isPinging)
        assertTrue(viewModel.state.value.results.isNotEmpty())

        viewModel.onHostChange("other.local")
        viewModel.onCountChanged(16)
        viewModel.onModeChanged(PingMode.CONTINUOUS)

        assertEquals(PingTargetOptions("router.local", 8), viewModel.state.value.resultTarget)
    }

    @Test
    fun `opening a saved target prefills input and waits for Start`() = runTest {
        viewModel.startPing("old.local", 4)
        testScheduler.runCurrent()
        val historyCount = fakePingHistoryDao.inserted.size
        val saved = PingTargetOptions("router.local", 16)

        assertTrue(viewModel.loadTarget(saved))
        assertEquals(PingUiState(host = "router.local", selectedCount = 16), viewModel.state.value)
        assertEquals(historyCount, fakePingHistoryDao.inserted.size)
        assertFalse(fakeServiceController.startCalled)

        val state = viewModel.state.value
        viewModel.startPing(state.host, state.selectedCount)
        testScheduler.runCurrent()
        assertEquals("router.local", fakePingHistoryDao.inserted.last().host)
        assertEquals(16, fakePingHistoryDao.inserted.last().sentCount)
    }

    @Test
    fun `reapplying a deep link during restoration preserves the opened target options`() = runTest {
        val savedState = SavedStateHandle()
        val linked = PingViewModel(fakePinger, fakePingHistoryDao, fakeServiceController, savedState, interception, localTargets)
        linked.applyInitialHost("from-link.local")
        assertEquals("from-link.local", linked.state.value.host)
        assertTrue(linked.loadTarget(PingTargetOptions("saved.local", 16)))

        linked.applyInitialHost("from-link.local")
        assertEquals(PingUiState(host = "saved.local", selectedCount = 16), linked.state.value)

        val restored = PingViewModel(fakePinger, fakePingHistoryDao, fakeServiceController, savedState, interception, localTargets)
        restored.applyInitialHost("from-link.local")
        assertEquals(PingUiState(host = "saved.local", selectedCount = 16), restored.state.value)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())

        restored.applyInitialHost("new-link.local")
        assertEquals("new-link.local", restored.state.value.host)
    }

    @Test
    fun `a saved continuous target stays idle until Start and cannot replace an active run`() = runTest {
        val saved = PingTargetOptions("router.local", null)
        fakePinger.holdOpen = true

        assertTrue(viewModel.loadTarget(saved))
        assertEquals(PingMode.CONTINUOUS, viewModel.state.value.mode)
        assertFalse(fakeServiceController.startCalled)
        viewModel.startPing(viewModel.state.value.host, viewModel.state.value.selectedCount)
        assertTrue(fakeServiceController.startCalled)

        assertFalse(viewModel.loadTarget(PingTargetOptions("other.local", 8)))
        assertEquals("router.local", viewModel.state.value.host)
        assertEquals(saved, viewModel.state.value.resultTarget)
        viewModel.stopPing()
    }

    @Test
    fun `onHostChange updates host`() = runTest {
        viewModel.state.test {
            awaitItem()

            viewModel.onHostChange("8.8.8.8")
            assertEquals("8.8.8.8", awaitItem().host)

            viewModel.onHostChange("1.1.1.1")
            assertEquals("1.1.1.1", awaitItem().host)
        }
    }

    @Test
    fun `startPing collects results from flow and computes summary`() = runTest {
        val result1 = PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64, ip = "8.8.8.8")
        val result2 = PingResult(sequenceNumber = 2, latencyMs = 12.0f, ttl = 64, ip = "8.8.8.8")
        val result3 = PingResult(sequenceNumber = 3, latencyMs = 8.0f, ttl = 64, ip = "8.8.8.8")
        fakePinger.results = listOf(result1, result2, result3)

        viewModel.state.test {
            awaitItem()

            viewModel.startPing("8.8.8.8", 3)

            val finalState = awaitStateWhere { !it.isPinging }

            assertFalse(finalState.isPinging)
            assertEquals(3, finalState.results.size)
            assertEquals(result1, finalState.results[0])
            assertEquals(result2, finalState.results[1])
            assertEquals(result3, finalState.results[2])
            assertNull(finalState.error)

            val summary = finalState.summary
            assertNotNull(summary)
            assertEquals(3, summary!!.transmitted)
            assertEquals(3, summary.received)
            assertEquals(0f, summary.lossPercent)
            assertEquals(8.0f, summary.minMs)
            assertEquals(12.0f, summary.maxMs)
        }
    }

    @Test
    fun `startPing with error shows error and clears isPinging`() = runTest {
        fakePinger.error = RuntimeException("Network unreachable")

        viewModel.state.test {
            awaitItem()

            viewModel.startPing("bad.host", 4)

            val finalState = awaitStateWhere { !it.isPinging && it.error != null }
            assertFalse(finalState.isPinging)
            assertEquals(UiText.Dynamic("Network unreachable"), finalState.error)
            assertTrue(finalState.results.isEmpty())
        }
    }

    @Test
    fun `stopPing sets isPinging to false and computes summary`() = runTest {
        val result1 = PingResult(sequenceNumber = 1, latencyMs = 15.0f, ttl = 64, ip = "8.8.8.8")
        fakePinger.results = listOf(result1)

        viewModel.startPing("8.8.8.8", 4)

        assertFalse(viewModel.state.value.isPinging)
        assertNotNull(viewModel.state.value.summary)

        viewModel.stopPing()
        assertFalse(viewModel.state.value.isPinging)
        assertNotNull(viewModel.state.value.summary)
    }

    @Test
    fun `startPing resets previous results and error`() = runTest {
        fakePinger.error = RuntimeException("First failure")

        viewModel.state.test {
            awaitItem()

            viewModel.startPing("8.8.8.8", 4)
            awaitStateWhere { !it.isPinging && it.error != null }

            fakePinger.error = null
            fakePinger.results = listOf(
                PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
            )

            viewModel.startPing("8.8.8.8", 1)

            val finalState = awaitStateWhere { !it.isPinging }
            assertNull(finalState.error)
            assertEquals(1, finalState.results.size)
        }
    }

    @Test
    fun `startPing with timeout results computes loss percentage`() = runTest {
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
            PingResult(sequenceNumber = 2, isTimeout = true),
            PingResult(sequenceNumber = 3, latencyMs = 12.0f, ttl = 64),
        )

        viewModel.state.test {
            awaitItem()

            viewModel.startPing("8.8.8.8", 3)

            val finalState = awaitStateWhere { !it.isPinging }
            val summary = finalState.summary
            assertNotNull(summary)
            assertEquals(3, summary!!.transmitted)
            assertEquals(2, summary.received)
            assertTrue(summary.lossPercent > 33f)
            assertTrue(summary.lossPercent < 34f)
        }
    }

    @Test
    fun `onModeChanged switches mode`() = runTest {
        viewModel.state.test {
            awaitItem()
            viewModel.onModeChanged(PingMode.CONTINUOUS)
            assertEquals(PingMode.CONTINUOUS, awaitItem().mode)
        }
    }

    @Test
    fun `onModeChanged ignored while pinging`() = runTest {
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
        )
        viewModel.startPing("8.8.8.8", 4)
        assertEquals(PingMode.FIXED, viewModel.state.value.mode)
    }

    @Test
    fun `continuous mode uses rolling buffer`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        val manyResults = (1..150).map {
            PingResult(sequenceNumber = it, latencyMs = it.toFloat(), ttl = 64)
        }
        fakePinger.continuousResults = manyResults

        viewModel.state.test {
            awaitItem() // current state (mode=CONTINUOUS)

            viewModel.startPing("8.8.8.8", 0)
            val finalState = awaitStateWhere { !it.isPinging }

            assertEquals(100, finalState.results.size)
            assertEquals(51, finalState.results.first().sequenceNumber)
            assertEquals(150, finalState.results.last().sequenceNumber)
            assertEquals(150, finalState.totalSent)
            assertEquals(150, finalState.totalReceived)
        }
    }

    @Test
    fun `continuous mode computes live summary each packet`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
            PingResult(sequenceNumber = 2, latencyMs = 20.0f, ttl = 64),
            PingResult(sequenceNumber = 3, isTimeout = true),
        )

        viewModel.state.test {
            awaitItem() // current state (mode=CONTINUOUS)

            viewModel.startPing("8.8.8.8", 0)
            val finalState = awaitStateWhere { !it.isPinging }

            assertNotNull(finalState.summary)
            assertEquals(3, finalState.totalSent)
            assertEquals(2, finalState.totalReceived)
        }
    }

    @Test
    fun `continuous mode does not save with zero packets`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        fakePinger.continuousResults = emptyList()

        viewModel.startPing("8.8.8.8", 0)
        viewModel.stopPing()

        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `fixed mode saves history with FIXED mode tag`() = runTest {
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
        )

        viewModel.startPing("8.8.8.8", 1)

        assertEquals(1, fakePingHistoryDao.inserted.size)
        assertEquals("FIXED", fakePingHistoryDao.inserted[0].mode)
    }

    @Test
    fun `continuous mode saves history with CONTINUOUS mode tag`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
            PingResult(sequenceNumber = 2, latencyMs = 12.0f, ttl = 64),
        )

        viewModel.startPing("8.8.8.8", 0)

        assertEquals(1, fakePingHistoryDao.inserted.size)
        assertEquals("CONTINUOUS", fakePingHistoryDao.inserted[0].mode)
        assertEquals(2, fakePingHistoryDao.inserted[0].sentCount)
        assertEquals(2, fakePingHistoryDao.inserted[0].receivedCount)
    }

    @Test
    fun `continuous mode starts service`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
        )

        viewModel.startPing("8.8.8.8", 0)

        assertTrue(fakeServiceController.startCalled)
    }

    @Test
    fun `continuous mode stops service on completion`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
        )

        viewModel.startPing("8.8.8.8", 0)

        assertTrue(fakeServiceController.stopCalled)
    }

    @Test
    fun `fixed mode does not start service`() = runTest {
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
        )

        viewModel.startPing("8.8.8.8", 1)

        assertFalse(fakeServiceController.startCalled)
    }

    @Test
    fun `continuous mode updates notification`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10.0f, ttl = 64),
            PingResult(sequenceNumber = 2, latencyMs = 12.0f, ttl = 64),
        )

        viewModel.startPing("8.8.8.8", 0)

        assertEquals(2, fakeServiceController.lastNotificationSent)
    }

    @Test
    fun `continuous mode uses cumulative stats for summary`() = runTest {
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        val manyResults = (1..150).map {
            PingResult(sequenceNumber = it, latencyMs = it.toFloat(), ttl = 64)
        }
        fakePinger.continuousResults = manyResults

        viewModel.state.test {
            awaitItem()

            viewModel.startPing("8.8.8.8", 0)
            val finalState = awaitStateWhere { !it.isPinging }
            val summary = checkNotNull(finalState.summary)

            assertEquals(1.0f, summary.minMs)
            assertEquals(150.0f, summary.maxMs)
            assertEquals(150, summary.transmitted)
            assertEquals(150, summary.received)
        }
    }

    // ------------------------------------------------------------------------------------------
    // Timeout visibility: Android's ping prints NOTHING for a lost packet, so every case below
    // is one the parser alone can never surface — the ViewModel has to derive the loss.
    // ------------------------------------------------------------------------------------------

    // The original complaint: a dead host in fixed mode used to end with an empty list and no
    // summary — the screen showed nothing at all.
    @Test
    fun `a dead host in fixed mode shows every packet as a timeout`() = runTest {
        fakePinger.results = emptyList()

        viewModel.startPing("10.255.255.1", 4)

        val state = viewModel.state.value
        assertEquals(4, state.results.size)
        assertTrue(state.results.all { it.isTimeout })
        assertEquals(listOf(1, 2, 3, 4), state.results.map { it.sequenceNumber })
        assertEquals(4, state.totalSent)
        assertEquals(0, state.totalReceived)
        assertEquals(100f, state.summary?.lossPercent)
        assertFalse(state.isPinging)
    }

    @Test
    fun `a skipped sequence number appears as a timeout row between its neighbours`() = runTest {
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10f, ttl = 56, ip = "1.1.1.1"),
            PingResult(sequenceNumber = 3, latencyMs = 12f, ttl = 56, ip = "1.1.1.1"),
        )

        viewModel.startPing("example.com", 3)

        val state = viewModel.state.value
        assertEquals(listOf(1, 2, 3), state.results.map { it.sequenceNumber })
        assertTrue(state.results[1].isTimeout)
        assertEquals(3, state.totalSent)
        assertEquals(2, state.totalReceived)
    }

    // PingScreen keys its list on sequenceNumber; a duplicate row here would be the repo's
    // known LazyColumn duplicate-key crash. The late reply must replace, not append.
    @Test
    fun `a late reply upgrades its synthetic timeout row without duplicating the key`() = runTest {
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10f, ttl = 56, ip = "1.1.1.1"),
            PingResult(sequenceNumber = 4, latencyMs = 11f, ttl = 56, ip = "1.1.1.1"),
            PingResult(sequenceNumber = 2, latencyMs = 900f, ttl = 56, ip = "1.1.1.1"),
        )

        viewModel.startPing("example.com", 4)

        val state = viewModel.state.value
        assertEquals(listOf(1, 2, 3, 4), state.results.map { it.sequenceNumber })
        assertEquals(state.results.size, state.results.map { it.sequenceNumber }.distinct().size)
        assertEquals(900f, state.results[1].latencyMs)
        assertTrue(state.results[2].isTimeout)
        assertEquals(4, state.totalSent)
        assertEquals(3, state.totalReceived)
    }

    // Total silence with the stream still open — no later reply ever reveals the gap, so only
    // the watchdog can paint it. Virtual time: first synthetic row after 3s, then 1/s.
    @Test
    fun `continuous silence paints watchdog timeout rows`() = runTest {
        try {
            fakePinger.holdOpen = true
            fakePinger.continuousResults = emptyList()
            viewModel.onModeChanged(PingMode.CONTINUOUS)

            viewModel.startPing("10.255.255.1", 0)
            advanceTimeBy(3_001)
            assertEquals(1, viewModel.state.value.results.size)

            advanceTimeBy(2_000)
            val state = viewModel.state.value
            assertEquals(3, state.results.size)
            assertTrue(state.results.all { it.isTimeout })
            assertEquals(listOf(1, 2, 3), state.results.map { it.sequenceNumber })
            assertEquals(3, state.totalSent)
            assertEquals(100f, state.summary?.lossPercent)
            // Watchdog synthetics drive the foreground notification too — a dead host must
            // show 100% loss there, not a frozen last-known value.
            assertEquals(3, fakeServiceController.lastNotificationSent)
            assertEquals(100f, fakeServiceController.lastNotificationLoss)
        } finally {
            // A failed assertion must still stop the watchdog — its self-perpetuating
            // delay loop otherwise hangs runTest's advance-until-idle cleanup forever.
            viewModel.stopPing()
        }
    }

    // A real reply restarts the silence clock. The reply is delayed to t=1500 so the two
    // behaviours diverge: with the reset, the next synthetic row lands at t=4500; without it,
    // the watchdog started at t=0 would fire at t=3000 — which the mid-window assertion catches.
    @Test
    fun `a reply resets the watchdog silence window`() = runTest {
        try {
            fakePinger.holdOpen = true
            fakePinger.emitDelayMs = 1_500
            fakePinger.continuousResults = listOf(
                PingResult(sequenceNumber = 1, latencyMs = 10f, ttl = 56, ip = "1.1.1.1"),
            )
            viewModel.onModeChanged(PingMode.CONTINUOUS)

            viewModel.startPing("example.com", 0)
            advanceTimeBy(3_100)
            // t=3100: an un-reset watchdog would have fired at t=3000; the reset one waits to 4500.
            assertEquals(1, viewModel.state.value.results.size)

            advanceTimeBy(1_500)
            val state = viewModel.state.value
            assertEquals(2, state.results.size)
            assertTrue(state.results[1].isTimeout)
        } finally {
            // A failed assertion must still stop the watchdog — its self-perpetuating
            // delay loop otherwise hangs runTest's advance-until-idle cleanup forever.
            viewModel.stopPing()
        }
    }

    // A hung fixed run paints progressively but never invents more packets than were asked for.
    @Test
    fun `watchdog rows stop at the fixed count`() = runTest {
        try {
            fakePinger.holdOpen = true
            fakePinger.results = emptyList()

            viewModel.startPing("10.255.255.1", 2)
            advanceTimeBy(10_000)

            assertEquals(2, viewModel.state.value.results.size)
            assertTrue(viewModel.state.value.results.all { it.isTimeout })
        } finally {
            // A failed assertion must still stop the watchdog — its self-perpetuating
            // delay loop otherwise hangs runTest's advance-until-idle cleanup forever.
            viewModel.stopPing()
        }
    }

    // Stopping is not losing: the un-pinged remainder of a cancelled fixed run was never sent,
    // so nothing may be fabricated for it.
    @Test
    fun `cancelling a fixed run does not fabricate trailing timeouts`() = runTest {
        fakePinger.holdOpen = true
        fakePinger.results = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10f, ttl = 56, ip = "1.1.1.1"),
        )

        viewModel.startPing("example.com", 4)
        viewModel.stopPing()

        assertEquals(1, viewModel.state.value.results.size)
        assertEquals(1, viewModel.state.value.totalSent)
    }

    // Some ping variants DO print a per-packet failure line ("no answer", "Destination Host
    // Unreachable"), which the parser emits as a real isTimeout result. If the watchdog already
    // painted that seq, the parser's copy must be dropped — one lost packet, one row, once.
    @Test
    fun `a parser timeout for a watchdog-painted seq does not double count`() = runTest {
        fakePinger.holdOpen = true
        fakePinger.emitDelayMs = 3_500
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, isTimeout = true),
        )
        viewModel.onModeChanged(PingMode.CONTINUOUS)

        try {
            viewModel.startPing("10.255.255.1", 0)
            advanceTimeBy(3_100)
            // Watchdog painted seq 1 at t=3000.
            assertEquals(1, viewModel.state.value.results.size)

            advanceTimeBy(500)
            // t=3600: the parser's own timeout for seq 1 arrived at t=3500 — and changed nothing.
            val state = viewModel.state.value
            assertEquals(1, state.results.count { it.sequenceNumber == 1 })
            assertEquals(1, state.totalSent)
            assertEquals(0, state.totalReceived)
        } finally {
            viewModel.stopPing()
        }
    }

    // A duplicated reply — ping prints "(DUP!)" lines the unanchored reply regex still parses —
    // is dropped by reconcile, and its latency must not leak into the cumulative min/max that
    // feed the live summary and ping history.
    @Test
    fun `a dropped duplicate reply does not pollute the cumulative stats`() = runTest {
        fakePinger.continuousResults = listOf(
            PingResult(sequenceNumber = 1, latencyMs = 10f, ttl = 56, ip = "1.1.1.1"),
            PingResult(sequenceNumber = 1, latencyMs = 9_000f, ttl = 56, ip = "1.1.1.1"),
            PingResult(sequenceNumber = 2, latencyMs = 20f, ttl = 56, ip = "1.1.1.1"),
        )
        viewModel.onModeChanged(PingMode.CONTINUOUS)

        viewModel.startPing("example.com", 0)

        val summary = checkNotNull(viewModel.state.value.summary)
        assertEquals(20f, summary.maxMs)
        assertEquals(2, summary.transmitted)
        assertEquals(2, summary.received)
    }

    // Continuous mode keeps a 100-row window; crossing it must not confuse the gap logic or
    // the counters, and the window must hold the LAST 100 rows.
    @Test
    fun `crossing the rolling buffer keeps the last 100 rows and exact totals`() = runTest {
        fakePinger.continuousResults = (1..150).map {
            PingResult(sequenceNumber = it, latencyMs = it.toFloat(), ttl = 56, ip = "1.1.1.1")
        }
        viewModel.onModeChanged(PingMode.CONTINUOUS)

        viewModel.startPing("example.com", 0)

        val state = viewModel.state.value
        assertEquals(100, state.results.size)
        assertEquals((51..150).toList(), state.results.map { it.sequenceNumber })
        assertEquals(150, state.totalSent)
        assertEquals(150, state.totalReceived)
    }

    @Test
    fun `a run under a VPN that answers probes is flagged, in the export too`() = runTest {
        interception.intercepted = true

        viewModel.startPing("192.168.1.250", 1)

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.buildExportText(EXPORT_WARNING).contains(EXPORT_WARNING))
        assertEquals(listOf("192.168.1.250"), interception.checkedHosts)
    }

    @Test
    fun `an honest run carries no warning, even after a flagged one`() = runTest {
        interception.intercepted = true
        viewModel.startPing("192.168.1.250", 1)
        interception.intercepted = false

        viewModel.startPing("192.168.1.1", 1)

        assertFalse(viewModel.state.value.vpnAnswering)
        assertFalse(viewModel.state.value.vpnAnsweredDuringRun)
        assertFalse(viewModel.buildExportText(EXPORT_WARNING).contains(EXPORT_WARNING))
    }

    @Test
    fun `a check that finishes after the next run started does not flag it`() = runTest {
        val slow = CompletableDeferred<Unit>()
        interception.intercepted = true
        interception.gate = slow
        viewModel.startPing("192.168.1.250", 1)
        interception.intercepted = false
        interception.gate = null
        viewModel.startPing("192.168.1.1", 1)
        interception.intercepted = true

        slow.complete(Unit)

        assertFalse(viewModel.state.value.vpnAnswering)
    }

    @Test
    fun `opening a saved target drops a pending warning`() = runTest {
        val slow = CompletableDeferred<Unit>()
        interception.intercepted = true
        interception.gate = slow
        viewModel.startPing("192.168.1.250", 1)

        viewModel.loadTarget(PingTargetOptions("example.com", 4))
        slow.complete(Unit)

        assertFalse(viewModel.state.value.vpnAnswering)
    }

    // ------------------------------------------------------------------------------------------
    // History: a run is saved only once its own VPN verdict is in, and only if that is clean.
    // ------------------------------------------------------------------------------------------

    private val oneReply = listOf(PingResult(sequenceNumber = 1, latencyMs = 10f, ttl = 64, ip = "192.168.1.250"))

    private fun holdChecks(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { interception.gate = it }

    @Test
    fun `a flagged run is not saved`() = runTest {
        fakePinger.results = oneReply
        interception.intercepted = true

        viewModel.startPing("192.168.1.250", 1)

        assertFalse(viewModel.state.value.isPinging)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `saving waits for the verdict and an honest run is then saved once`() = runTest {
        fakePinger.results = oneReply
        val verdict = holdChecks()

        viewModel.startPing("192.168.1.1", 1)
        assertFalse(viewModel.state.value.isPinging)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
        verdict.complete(Unit)

        assertEquals(listOf("192.168.1.1"), fakePingHistoryDao.inserted.map { it.host })
    }

    @Test
    fun `a warning still pending when the run completes appears and keeps the run out of history`() = runTest {
        fakePinger.results = oneReply
        val verdict = holdChecks()

        viewModel.startPing("192.168.1.250", 1)
        assertFalse(viewModel.state.value.isPinging)
        assertFalse(viewModel.state.value.vpnAnswering)
        interception.intercepted = true
        verdict.complete(Unit)

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.state.value.vpnAnsweredDuringRun)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `a pending warning survives stopPing in both modes`() = runTest {
        PingMode.entries.forEach { mode ->
            fakePinger.holdOpen = true
            fakePinger.results = oneReply
            fakePinger.continuousResults = oneReply
            viewModel.onModeChanged(mode)
            interception.intercepted = false
            val verdict = holdChecks()

            viewModel.startPing("192.168.1.250", 4)
            viewModel.stopPing()
            assertFalse(viewModel.state.value.isPinging)
            interception.intercepted = true
            verdict.complete(Unit)

            assertTrue(viewModel.state.value.vpnAnswering, mode.name)
            assertTrue(viewModel.state.value.vpnAnsweredDuringRun, mode.name)
        }
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
        assertFalse(fakeServiceController.updatedWhileStopped)
    }

    @Test
    fun `an honest run stopped before its verdict is saved exactly once`() = runTest {
        PingMode.entries.forEach { mode ->
            fakePingHistoryDao.inserted.clear()
            fakePinger.holdOpen = true
            fakePinger.results = oneReply
            fakePinger.continuousResults = oneReply
            viewModel.onModeChanged(mode)
            val verdict = holdChecks()

            viewModel.startPing("192.168.1.1", 4)
            viewModel.stopPing()
            viewModel.stopPing()
            assertTrue(fakePingHistoryDao.inserted.isEmpty(), mode.name)
            verdict.complete(Unit)
            testScheduler.advanceUntilIdle()

            assertEquals(listOf(mode.name), fakePingHistoryDao.inserted.map { it.mode })
            assertEquals(1, fakePingHistoryDao.inserted.single().sentCount)
        }
    }

    @Test
    fun `the saved row is the finished run even after the form changes during the wait`() = runTest {
        fakePinger.results = oneReply
        val verdict = holdChecks()
        viewModel.onHostChange("first.local")
        viewModel.startPing("first.local", 1)

        viewModel.onHostChange("edited.local")
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        verdict.complete(Unit)

        val saved = fakePingHistoryDao.inserted.single()
        assertEquals("first.local", saved.host)
        assertEquals("FIXED", saved.mode)
        assertEquals(1, saved.sentCount)
    }

    @Test
    fun `opening a saved target during the wait still saves the honest run`() = runTest {
        fakePinger.results = oneReply
        val verdict = holdChecks()
        viewModel.startPing("first.local", 1)

        assertTrue(viewModel.loadTarget(PingTargetOptions("other.local", 16)))
        verdict.complete(Unit)

        assertEquals(listOf("first.local"), fakePingHistoryDao.inserted.map { it.host })
        assertEquals(1, fakePingHistoryDao.inserted.single().sentCount)
    }

    @Test
    fun `opening a saved target during the wait still drops the flagged run`() = runTest {
        fakePinger.results = oneReply
        val verdict = holdChecks()
        viewModel.startPing("192.168.1.250", 1)

        viewModel.loadTarget(PingTargetOptions("other.local", 16))
        interception.intercepted = true
        verdict.complete(Unit)

        assertEquals(PingUiState(host = "other.local", selectedCount = 16), viewModel.state.value)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `each run is saved or dropped by its own verdict when a new run starts during the wait`() = runTest {
        fakePinger.results = oneReply
        val first = holdChecks()
        viewModel.startPing("flagged.local", 1)
        val second = holdChecks()
        viewModel.startPing("honest.local", 1)

        interception.intercepted = true
        first.complete(Unit)
        assertFalse(viewModel.state.value.vpnAnsweredDuringRun)
        interception.intercepted = false
        second.complete(Unit)

        assertEquals(listOf("honest.local"), fakePingHistoryDao.inserted.map { it.host })
    }

    @Test
    fun `an earlier honest run is saved although the next run is flagged first`() = runTest {
        fakePinger.results = oneReply
        val first = holdChecks()
        viewModel.startPing("honest.local", 1)
        interception.gate = null
        interception.intercepted = true
        viewModel.startPing("flagged.local", 1)

        interception.intercepted = false
        first.complete(Unit)

        assertEquals(listOf("honest.local"), fakePingHistoryDao.inserted.map { it.host })
        assertTrue(viewModel.state.value.vpnAnsweredDuringRun)
    }

    @Test
    fun `clearing the ViewModel during the wait saves an honest run once`() = runTest {
        fakePinger.results = oneReply
        val store = ViewModelStore().apply { put("ping", viewModel) }
        val verdict = holdChecks()
        viewModel.startPing("192.168.1.1", 1)

        store.clear()
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
        verdict.complete(Unit)

        assertEquals(listOf("192.168.1.1"), fakePingHistoryDao.inserted.map { it.host })
    }

    @Test
    fun `clearing the ViewModel mid-run waits for the pending verdict`() = runTest {
        listOf(false, true).forEach { intercepted ->
            PingMode.entries.forEach { mode ->
                fakePingHistoryDao.inserted.clear()
                fakePinger.holdOpen = true
                fakePinger.results = oneReply
                fakePinger.continuousResults = oneReply
                val cleared = PingViewModel(
                    fakePinger, fakePingHistoryDao, fakeServiceController, SavedStateHandle(), interception, localTargets,
                )
                val store = ViewModelStore().apply { put("ping", cleared) }
                cleared.onModeChanged(mode)
                interception.intercepted = false
                val verdict = holdChecks()
                cleared.startPing("192.168.1.1", 4)

                store.clear()
                testScheduler.runCurrent()
                assertTrue(fakePingHistoryDao.inserted.isEmpty())
                interception.intercepted = intercepted
                verdict.complete(Unit)
                testScheduler.advanceUntilIdle()

                assertEquals(if (intercepted) 0 else 1, fakePingHistoryDao.inserted.size, "$mode $intercepted")
            }
        }
        assertFalse(fakeServiceController.updatedWhileStopped)
    }

    // ------------------------------------------------------------------------------------------
    // Continuous runs: the VPN can change while they are going.
    // ------------------------------------------------------------------------------------------

    private fun startHeldContinuousRun(host: String = "192.168.1.250") {
        fakePinger.holdOpen = true
        fakePinger.continuousResults = oneReply
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        viewModel.startPing(host, 0)
    }

    @Test
    fun `a VPN turned on during a continuous run raises the warning and the run is not saved`() = runTest {
        try {
            startHeldContinuousRun()
            assertFalse(viewModel.state.value.vpnAnswering)

            interception.intercepted = true
            advanceTimeBy(29_999)
            assertFalse(viewModel.state.value.vpnAnswering)
            advanceTimeBy(2)

            assertTrue(viewModel.state.value.vpnAnswering)
            assertTrue(fakeServiceController.lastNotificationVpnAnswered)
        } finally {
            viewModel.stopPing()
        }
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `a VPN turned off during a continuous run keeps the run marked and unsaved`() = runTest {
        try {
            interception.intercepted = true
            startHeldContinuousRun()
            assertTrue(viewModel.state.value.vpnAnswering)

            interception.intercepted = false
            advanceTimeBy(30_001)

            val state = viewModel.state.value
            assertFalse(state.vpnAnswering)
            assertTrue(state.vpnAnsweredDuringRun)
            assertEquals(R.string.ping_warning_vpn_answered_earlier, vpnWarning(state))
            assertTrue(viewModel.buildExportText(EXPORT_WARNING).contains(EXPORT_WARNING))
            // The loss figure still counts the faked replies, so the notification stays marked.
            advanceTimeBy(5_000)
            assertTrue(fakeServiceController.lastNotificationVpnAnswered)
        } finally {
            viewModel.stopPing()
        }
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `the warning follows a VPN that is turned back on`() = runTest {
        try {
            interception.intercepted = true
            startHeldContinuousRun()
            interception.intercepted = false
            advanceTimeBy(30_001)
            interception.intercepted = true
            advanceTimeBy(30_000)

            assertTrue(viewModel.state.value.vpnAnswering)
            assertEquals(R.string.ping_warning_vpn_answering, vpnWarning(viewModel.state.value))
        } finally {
            viewModel.stopPing()
        }
    }

    @Test
    fun `an honest continuous run is rechecked until it stops and saved once`() = runTest {
        try {
            startHeldContinuousRun()
            advanceTimeBy(90_001)
            assertEquals(4, interception.checkedHosts.size)
            assertNull(vpnWarning(viewModel.state.value))
            assertFalse(fakeServiceController.lastNotificationVpnAnswered)
        } finally {
            viewModel.stopPing()
        }
        testScheduler.advanceUntilIdle()

        // One more check as the run ends, and none afterwards.
        assertEquals(5, interception.checkedHosts.size)
        assertEquals(1, fakePingHistoryDao.inserted.size)
    }

    @Test
    fun `a VPN turned on just before Stop keeps the run out of history`() = runTest {
        try {
            startHeldContinuousRun()
            interception.intercepted = true
        } finally {
            viewModel.stopPing()
        }

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
        assertFalse(fakeServiceController.updatedWhileStopped)
    }

    @Test
    fun `a recheck still running at Stop decides whether the run is saved`() = runTest {
        val recheck: CompletableDeferred<Unit>
        try {
            startHeldContinuousRun()
            recheck = holdChecks()
            advanceTimeBy(30_001)
            assertEquals(2, interception.checkedHosts.size)
        } finally {
            viewModel.stopPing()
        }
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
        interception.intercepted = true
        recheck.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `checks do not pile up while one is slow`() = runTest {
        val slow = holdChecks()
        try {
            startHeldContinuousRun()
            advanceTimeBy(120_000)
            assertEquals(1, interception.checkedHosts.size)

            interception.gate = null
            slow.complete(Unit)
            advanceTimeBy(30_001)
            assertEquals(2, interception.checkedHosts.size)
        } finally {
            viewModel.stopPing()
        }
    }

    @Test
    fun `the notification is marked as soon as the verdict arrives, without waiting for a packet`() = runTest {
        fakePinger.holdOpen = true
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        val verdict = holdChecks()
        try {
            viewModel.startPing("192.168.1.250", 0)
            assertEquals(0, fakeServiceController.notificationUpdates)

            interception.intercepted = true
            verdict.complete(Unit)
            testScheduler.runCurrent()

            assertEquals(1, fakeServiceController.notificationUpdates)
            assertTrue(fakeServiceController.lastNotificationVpnAnswered)
        } finally {
            viewModel.stopPing()
        }
    }

    @Test
    fun `a new run replaces the rechecks and notification marking of the one before`() = runTest {
        try {
            interception.intercepted = true
            startHeldContinuousRun("old.local")
            interception.intercepted = false
            viewModel.startPing("new.local", 0)
            testScheduler.runCurrent()
            interception.checkedHosts.clear()

            advanceTimeBy(30_001)

            assertEquals(listOf("new.local"), interception.checkedHosts)
            assertNull(vpnWarning(viewModel.state.value))
            assertFalse(fakeServiceController.lastNotificationVpnAnswered)
        } finally {
            viewModel.stopPing()
        }
    }

    // ------------------------------------------------------------------------------------------
    // A VPN that fakes ICMP without completing TCP handshakes (issue #236).
    // ------------------------------------------------------------------------------------------

    private fun unusedAddressesReply(afterMs: Long = 3_021) {
        UNUSED_IPV4_HOSTS.forEach { address ->
            fakePinger.flowsByHost[address] = flow {
                delay(afterMs)
                emit(PingResult(sequenceNumber = 1, latencyMs = afterMs.toFloat(), ttl = 64, ip = address))
            }
        }
    }

    private fun TestScope.pingThroughVpn() {
        interception.throughVpn = true
        fakePinger.results = oneReply
        viewModel.startPing("192.168.1.250", 1)
        testScheduler.advanceUntilIdle()
    }

    @Test
    fun `replies from addresses nothing holds flag a run the TCP check passed`() = runTest {
        unusedAddressesReply()

        pingThroughVpn()

        assertTrue(viewModel.state.value.vpnAnswering)
        assertEquals(R.string.ping_warning_vpn_answering, vpnWarning(viewModel.state.value))
        assertTrue(viewModel.buildExportText(EXPORT_WARNING).contains(EXPORT_WARNING))
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `a VPN that leaves unused addresses silent carries no warning`() = runTest {
        UNUSED_IPV4_HOSTS.forEach { fakePinger.flowsByHost[it] = flow { awaitCancellation() } }

        pingThroughVpn()

        assertNull(vpnWarning(viewModel.state.value))
        assertEquals(1, fakePingHistoryDao.inserted.size)
    }

    @Test
    fun `one unused address replying is not enough to flag a run`() = runTest {
        unusedAddressesReply()
        fakePinger.flowsByHost[UNUSED_IPV4_HOSTS.last()] = flowOf(PingResult(sequenceNumber = 1, isTimeout = true))

        pingThroughVpn()

        assertNull(vpnWarning(viewModel.state.value))
        assertEquals(1, fakePingHistoryDao.inserted.size)
    }

    @Test
    fun `a reply later than the wait for an unused address is not counted`() = runTest {
        unusedAddressesReply(afterMs = 6_000)

        pingThroughVpn()

        assertNull(vpnWarning(viewModel.state.value))
        assertEquals(1, fakePingHistoryDao.inserted.size)
    }

    @Test
    fun `a ping of an unused address that fails is not a reply`() = runTest {
        UNUSED_IPV4_HOSTS.forEach { fakePinger.flowsByHost[it] = flow { throw IOException("no ping") } }

        pingThroughVpn()

        assertNull(vpnWarning(viewModel.state.value))
        assertNull(viewModel.state.value.error)
        assertEquals(1, fakePingHistoryDao.inserted.size)
    }

    @Test
    fun `no unused address is pinged when the target stays out of the VPN`() = runTest {
        unusedAddressesReply()
        interception.outsideVpn = setOf("192.168.1.250")

        pingThroughVpn()

        assertEquals(listOf("192.168.1.250"), fakePinger.hosts)
        assertNull(vpnWarning(viewModel.state.value))
    }

    @Test
    fun `no unused address is pinged when the VPN does not carry them`() = runTest {
        unusedAddressesReply()
        interception.outsideVpn = UNUSED_IPV4_HOSTS.toSet()

        pingThroughVpn()

        assertEquals(listOf("192.168.1.250"), fakePinger.hosts)
        assertNull(vpnWarning(viewModel.state.value))
    }

    // Fixed runs: too short for periodic checks, so checked at the start and as they end.
    // ------------------------------------------------------------------------------------------

    @Test
    fun `a fixed run is checked at the start and again as it ends`() = runTest {
        fakePinger.holdOpen = true
        fakePinger.results = oneReply
        try {
            viewModel.startPing("192.168.1.1", 4)
            advanceTimeBy(90_000)
            assertEquals(1, interception.checkedHosts.size)
        } finally {
            viewModel.stopPing()
        }
        testScheduler.advanceUntilIdle()

        assertEquals(2, interception.checkedHosts.size)
        assertEquals(1, fakePingHistoryDao.inserted.size)
    }

    @Test
    fun `a VPN turned on during a fixed run raises the warning and the run is not saved`() = runTest {
        fakePinger.results = List(4) { oneReply.single().copy(sequenceNumber = it + 1) }
        fakePinger.emitDelayMs = 1_000
        viewModel.startPing("192.168.1.250", 4)
        advanceTimeBy(1_500)
        assertFalse(viewModel.state.value.vpnAnswering)

        interception.intercepted = true
        // The run ends on its own, with the VPN still on.
        testScheduler.advanceUntilIdle()

        assertFalse(viewModel.state.value.isPinging)
        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.state.value.vpnAnsweredDuringRun)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `a flagged fixed run is not asked about again as it ends`() = runTest {
        fakePinger.results = oneReply
        interception.intercepted = true

        viewModel.startPing("192.168.1.250", 1)

        assertEquals(1, interception.checkedHosts.size)
    }

    // Issue #250: some keyboards insert a space after punctuation. These two run the real
    // engine, whose host check is what crashed the app; neither host reaches a ping process.
    @Test
    fun `a host the engine refuses shows an error instead of crashing`() = runTest {
        val real = PingViewModel(PingerImpl(), fakePingHistoryDao, fakeServiceController, SavedStateHandle(), interception, localTargets)

        real.startPing("google com", 4)
        testScheduler.runCurrent()

        assertEquals(UiText.Resource(R.string.ping_error_invalid_host), real.state.value.error)
        assertFalse(real.state.value.isPinging)
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
    }

    @Test
    fun `a refused host in continuous mode never starts the foreground service`() = runTest {
        val real = PingViewModel(PingerImpl(), fakePingHistoryDao, fakeServiceController, SavedStateHandle(), interception, localTargets)
        real.onModeChanged(PingMode.CONTINUOUS)

        real.startPing("google com", 4)
        testScheduler.runCurrent()

        assertEquals(UiText.Resource(R.string.ping_error_invalid_host), real.state.value.error)
        assertFalse(real.state.value.isPinging)
        assertFalse(fakeServiceController.startCalled)
        assertTrue(interception.checkedHosts.isEmpty())
    }

    @Test
    fun `spaces typed after dots are removed before pinging`() = runTest {
        fakePinger.results = oneReply
        viewModel.onHostChange("192. 168. 1. 1 ")

        viewModel.startPing(viewModel.state.value.host, 1)
        testScheduler.runCurrent()

        assertEquals(listOf("192.168.1.1"), fakePinger.hosts)
        assertEquals("192.168.1.1", viewModel.state.value.host)
        assertEquals("192.168.1.1", fakePingHistoryDao.inserted.single().host)
    }

    @Test
    fun `a local target is not pinged while Android blocks the local network`() = runTest {
        localAccess.denied = true
        PingMode.entries.forEach { mode ->
            LOCAL_TARGETS.forEach { target ->
                viewModel.onModeChanged(mode)
                viewModel.startPing(target, 4)
                testScheduler.advanceUntilIdle()

                val state = viewModel.state.value
                assertTrue(state.localNetworkBlocked, "$mode $target")
                assertFalse(state.isPinging, "$mode $target")
                assertTrue(state.results.isEmpty(), "$mode $target")
                assertNull(state.error, "$mode $target")
            }
        }
        assertTrue(fakePinger.hosts.isEmpty())
        assertTrue(fakePingHistoryDao.inserted.isEmpty())
        // Stopping a service that has not posted its notification makes Android end the app.
        assertFalse(fakeServiceController.startCalled)
    }

    @Test
    fun `public targets are pinged while blocked, and local ones while allowed`() = runTest {
        fakePinger.results = listOf(PingResult(sequenceNumber = 1, latencyMs = 5f))
        val public = listOf("8.8.8.8", "example.com")

        localAccess.denied = true
        public.forEach { viewModel.startPing(it, 1) }
        assertFalse(viewModel.state.value.localNetworkBlocked)
        localAccess.denied = false
        LOCAL_TARGETS.forEach { viewModel.startPing(it, 1) }

        assertFalse(viewModel.state.value.localNetworkBlocked)
        assertEquals(public + LOCAL_TARGETS, fakePingHistoryDao.inserted.map { it.host })
    }

    @Test
    fun `a continuous ping of a public target starts its service while blocked`() = runTest {
        localAccess.denied = true
        fakePinger.continuousResults = listOf(PingResult(sequenceNumber = 1, latencyMs = 5f))
        viewModel.onModeChanged(PingMode.CONTINUOUS)

        viewModel.startPing("8.8.8.8", 4)

        assertTrue(fakeServiceController.startCalled)
        assertEquals(listOf("8.8.8.8"), fakePingHistoryDao.inserted.map { it.host })
    }

    @Test
    fun `a service that Android refuses after the lookup ends the run with an error`() = runTest {
        localAccess.denied = true
        fakeServiceController.startFailure = IllegalStateException("app is in background")
        viewModel.onModeChanged(PingMode.CONTINUOUS)

        viewModel.startPing("8.8.8.8", 4)

        assertFalse(viewModel.state.value.isPinging)
        assertEquals(UiText.Resource(R.string.ping_error_failed), viewModel.state.value.error)
        assertTrue(fakePinger.hosts.isEmpty())
    }

    @Test
    fun `stopping while the target is still being looked up starts nothing`() = runTest {
        localAccess.denied = true
        // The route question of the check waits, as a slow lookup would.
        interception.gate = CompletableDeferred()
        viewModel.onModeChanged(PingMode.CONTINUOUS)
        viewModel.startPing("192.168.1.1", 4)
        assertTrue(viewModel.state.value.isPinging)

        viewModel.pausePing()
        assertFalse(viewModel.state.value.isPaused)
        viewModel.stopPing()
        interception.gate?.complete(Unit)

        assertFalse(viewModel.state.value.isPinging)
        assertFalse(viewModel.state.value.localNetworkBlocked)
        assertTrue(fakePinger.hosts.isEmpty())
        assertFalse(fakeServiceController.startCalled)
    }

    @Test
    fun `the notice goes once access is back, and not before`() = runTest {
        localAccess.denied = true
        viewModel.startPing("192.168.1.1", 4)

        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.state.value.localNetworkBlocked)

        localAccess.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.state.value.localNetworkBlocked)
    }

    private companion object {
        val NAMES = mapOf(
            "nas.home" to "192.168.1.20",
            "ula.home" to "fd00::20",
            "linklocal.home" to "fe80::20",
            "example.com" to "93.184.216.34",
        )
        val LOCAL_TARGETS = listOf("192.168.1.1", "nas.home", "ula.home", "linklocal.home")
    }
}

private const val EXPORT_WARNING = "warning from resources"

/** Awaits the first emitted ping state satisfying [predicate]. */
private suspend fun TurbineTestContext<PingUiState>.awaitStateWhere(
    predicate: (PingUiState) -> Boolean,
): PingUiState {
    var item = awaitItem()
    while (!predicate(item)) item = awaitItem()
    return item
}
