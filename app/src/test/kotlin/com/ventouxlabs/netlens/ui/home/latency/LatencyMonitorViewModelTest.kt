package com.ventouxlabs.netlens.ui.home.latency

import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.testing.FakeDataStore
import com.ventouxlabs.netlens.core.data.testing.FakeKeyValueStore
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.ping.engine.Pinger
import com.ventouxlabs.netlens.feature.ping.engine.PingerImpl
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LatencyMonitorViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val pinger = FakePinger()
    private val detector = FakeProbeInterceptionDetector()
    private val localAccess = FakeLocalNetworkAccess()
    private val localTargets = testLocalTargetAccess(localAccess, names = mapOf("router.home" to "192.168.1.1"))
    private val preferences = UserPreferencesRepository(FakeDataStore(), FakeKeyValueStore())

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Runs [block] with an enabled monitor, and stops its endless loops before the test ends. */
    private fun monitorTest(block: suspend TestScope.(LatencyMonitorViewModel) -> Unit) = runTest(dispatcher) {
        preferences.setLatencyMonitorEnabled(true)
        val viewModel = LatencyMonitorViewModel(pinger, preferences, detector, localTargets)
        try {
            block(viewModel)
        } finally {
            viewModel.onPause()
            runCurrent()
        }
    }

    private suspend fun TestScope.reply(sequence: Int, latencyMs: Float = 12f) {
        pinger.replies.emit(PingResult(sequenceNumber = sequence, latencyMs = latencyMs))
        runCurrent()
    }

    private fun TestScope.passRecheckInterval() {
        advanceTimeBy(RECHECK_MS)
        runCurrent()
    }

    @Test
    fun `replies from a VPN that answers probes are not shown as latency`() = monitorTest { viewModel ->
        detector.intercepted = true
        runCurrent()

        reply(1)

        val state = viewModel.state.value
        assertTrue(state.vpnAnswering)
        assertTrue(state.dataPoints.isEmpty())
        assertNull(state.summary)
    }

    @Test
    fun `nothing is probed or shown before the first verdict`() = monitorTest { viewModel ->
        detector.gate = CompletableDeferred()
        runCurrent()

        reply(1)

        assertEquals(listOf("1.1.1.1"), detector.checkedHosts)
        assertTrue(pinger.hosts.isEmpty())
        assertTrue(viewModel.state.value.dataPoints.isEmpty())
    }

    @Test
    fun `an honest network records replies after one check`() = monitorTest { viewModel ->
        runCurrent()

        reply(1)
        reply(2)

        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(2, viewModel.state.value.dataPoints.size)
        assertEquals(listOf("1.1.1.1"), detector.checkedHosts)
    }

    @Test
    fun `a VPN turned on while monitoring clears the figures and records no more`() = monitorTest { viewModel ->
        runCurrent()
        reply(1)

        detector.intercepted = true
        passRecheckInterval()
        reply(2)

        val state = viewModel.state.value
        assertTrue(state.vpnAnswering)
        assertTrue(state.dataPoints.isEmpty())
        assertNull(state.summary)
    }

    @Test
    fun `recording resumes once the VPN stops answering`() = monitorTest { viewModel ->
        detector.intercepted = true
        runCurrent()

        detector.intercepted = false
        passRecheckInterval()
        reply(1)

        assertFalse(viewModel.state.value.vpnAnswering)
        assertEquals(1, viewModel.state.value.dataPoints.size)
    }

    @Test
    fun `the check repeats every thirty seconds, not with every reply`() = monitorTest { _ ->
        runCurrent()
        repeat(5) { reply(it) }
        advanceTimeBy(RECHECK_MS - 1)
        runCurrent()
        assertEquals(1, detector.checkedHosts.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, detector.checkedHosts.size)
    }

    @Test
    fun `a paused monitor stops checking and a resumed one checks again first`() = monitorTest { viewModel ->
        runCurrent()
        viewModel.onPause()
        runCurrent()

        advanceTimeBy(RECHECK_MS * 4)
        runCurrent()
        assertEquals(1, detector.checkedHosts.size)

        detector.intercepted = true
        viewModel.onResume()
        runCurrent()
        reply(1)

        assertEquals(2, detector.checkedHosts.size)
        assertTrue(viewModel.state.value.vpnAnswering)
        assertTrue(viewModel.state.value.dataPoints.isEmpty())
    }

    @Test
    fun `a failed ping stops the re-checks`() = monitorTest { viewModel ->
        pinger.failure = IllegalStateException("no ping")
        runCurrent()

        passRecheckInterval()
        passRecheckInterval()

        assertEquals(1, detector.checkedHosts.size)
        assertEquals(UiText.Resource(R.string.latency_error_failed), viewModel.state.value.error)
        assertFalse(viewModel.state.value.isRunning)
    }

    // PingerImpl ignores ping's exit status: an unresolvable name or an unreachable network
    // ends the flow normally, with nothing in it.
    @Test
    fun `a ping that exits without a reply is explained`() = monitorTest { viewModel ->
        pinger.output = emptyFlow()
        runCurrent()

        assertEquals(UiText.Resource(R.string.latency_error_no_reply), viewModel.state.value.error)
        assertFalse(viewModel.state.value.isRunning)
    }

    @Test
    fun `a ping that exits after only timeouts is explained`() = monitorTest { viewModel ->
        pinger.output = flowOf(PingResult(sequenceNumber = 1, isTimeout = true))
        runCurrent()

        assertEquals(UiText.Resource(R.string.latency_error_no_reply), viewModel.state.value.error)
    }

    @Test
    fun `a ping that exits after a reply is not called unanswered`() = monitorTest { viewModel ->
        pinger.output = flowOf(PingResult(sequenceNumber = 1, latencyMs = 12f))
        runCurrent()

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a ping the app cancels before any reply is not called unanswered`() = monitorTest { viewModel ->
        runCurrent()

        viewModel.onPause()
        runCurrent()

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `a run of timeouts that is still going shows no error`() = monitorTest { viewModel ->
        runCurrent()

        pinger.replies.emit(PingResult(sequenceNumber = 1, isTimeout = true))
        runCurrent()

        assertNull(viewModel.state.value.error)
        assertEquals(1, viewModel.state.value.dataPoints.size)
    }

    // Issue #250: the monitor's host is free text too, and it is saved, so a crash here would
    // come back every time the home screen opens.
    @Test
    fun `a saved host the engine refuses is reported instead of crashing`() = runTest(dispatcher) {
        preferences.setLatencyMonitorEnabled(true)
        preferences.setLatencyMonitorHost("google com")
        val viewModel = LatencyMonitorViewModel(PingerImpl(), preferences, detector, localTargets)
        try {
            runCurrent()

            assertEquals(UiText.Resource(R.string.latency_error_invalid_host), viewModel.state.value.error)
            assertFalse(viewModel.state.value.isRunning)
        } finally {
            viewModel.onPause()
            runCurrent()
        }
    }

    @Test
    fun `a failure without a message still sets an error`() = monitorTest { viewModel ->
        pinger.failure = IllegalStateException()
        runCurrent()

        assertEquals(UiText.Resource(R.string.latency_error_failed), viewModel.state.value.error)
    }

    // Versions before the fix for #250 saved the dialog's text with only the ends trimmed.
    @Test
    fun `a host saved with a space beside a dot is pinged without it`() = runTest(dispatcher) {
        preferences.setLatencyMonitorEnabled(true)
        preferences.setLatencyMonitorHost("google. com")
        val viewModel = LatencyMonitorViewModel(pinger, preferences, detector, localTargets)
        try {
            runCurrent()

            assertEquals(listOf("google.com"), pinger.hosts)
            assertEquals(listOf("google.com"), detector.checkedHosts)
            assertEquals("google.com", viewModel.state.value.host)
        } finally {
            viewModel.onPause()
            runCurrent()
        }
    }

    @Test
    fun `a local host is not pinged while blocked, and is once access is allowed`() = runTest(dispatcher) {
        localAccess.denied = true
        preferences.setLatencyMonitorEnabled(true)
        preferences.setLatencyMonitorHost("router.home")
        val viewModel = LatencyMonitorViewModel(pinger, preferences, detector, localTargets)
        try {
            runCurrent()

            assertTrue(viewModel.state.value.localNetworkBlocked)
            assertFalse(viewModel.state.value.isRunning)
            assertNull(viewModel.state.value.error)
            assertTrue(pinger.hosts.isEmpty())

            // To Settings and back.
            viewModel.onPause()
            runCurrent()
            localAccess.denied = false
            viewModel.onResume()
            runCurrent()

            assertFalse(viewModel.state.value.localNetworkBlocked)
            assertEquals(listOf("router.home"), pinger.hosts)
        } finally {
            viewModel.onPause()
            runCurrent()
        }
    }

    @Test
    fun `an address the pinger refuses is left to it while blocked`() = runTest(dispatcher) {
        localAccess.denied = true
        pinger.failure = IllegalArgumentException("Invalid host")
        preferences.setLatencyMonitorEnabled(true)
        preferences.setLatencyMonitorHost("fe80::1")
        val viewModel = LatencyMonitorViewModel(pinger, preferences, detector, localTargets)
        try {
            runCurrent()

            assertFalse(viewModel.state.value.localNetworkBlocked)
            assertEquals(listOf("fe80::1"), pinger.hosts)
        } finally {
            viewModel.onPause()
            runCurrent()
        }
    }

    @Test
    fun `a public host is monitored while the local network is blocked`() = monitorTest { viewModel ->
        localAccess.denied = true
        runCurrent()

        assertFalse(viewModel.state.value.localNetworkBlocked)
        assertEquals(listOf("1.1.1.1"), pinger.hosts)
    }

    private class FakePinger : Pinger {
        val replies = MutableSharedFlow<PingResult>()
        val hosts = mutableListOf<String>()
        var failure: Throwable? = null
        /** What a continuous run emits; [replies] never completes, as a live ping does not. */
        var output: Flow<PingResult> = replies

        override fun ping(host: String, count: Int, version: IpVersion): Flow<PingResult> = error("The monitor pings continuously")

        override suspend fun lacksAddress(host: String, version: IpVersion) = false

        override fun pingContinuous(host: String, version: IpVersion): Flow<PingResult> {
            hosts.add(host)
            return failure?.let { cause -> flow { throw cause } } ?: output
        }
    }

    private companion object {
        const val RECHECK_MS = 30_000L
    }
}
