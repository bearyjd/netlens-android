package com.ventouxlabs.netlens.feature.lanthroughput

import com.ventouxlabs.netlens.core.iperf.RefusalReason
import com.ventouxlabs.netlens.core.iperf.ThroughputDirection
import com.ventouxlabs.netlens.core.iperf.ThroughputOutcome
import com.ventouxlabs.netlens.core.iperf.ThroughputRequest
import com.ventouxlabs.netlens.core.iperf.ThroughputResult
import com.ventouxlabs.netlens.core.iperf.ThroughputRunner
import com.ventouxlabs.netlens.feature.lanthroughput.model.LanThroughputUiState
import com.ventouxlabs.netlens.feature.lanthroughput.model.RunState
import com.ventouxlabs.netlens.core.data.dao.LanThroughputHistoryDao
import com.ventouxlabs.netlens.core.data.model.LanThroughputHistoryEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LanThroughputViewModelTest {

    private class FakeRunner(override val isSupported: Boolean = true) : ThroughputRunner {
        val requests = mutableListOf<ThroughputRequest>()
        var result: ThroughputResult =
            ThroughputResult.Finished(ThroughputOutcome.Completed(bytes = 117_964_800, bitsPerSecond = 187_300_000.0, seconds = 5.04))
        var gate: CompletableDeferred<Unit>? = null
        var sawCancellation = false

        override suspend fun measure(request: ThroughputRequest): ThroughputResult {
            requests += request
            try {
                gate?.await()
            } catch (cancel: CancellationException) {
                sawCancellation = true
                throw cancel
            }
            return result
        }
    }

    private class FakeHistoryDao : LanThroughputHistoryDao {
        val inserted = mutableListOf<LanThroughputHistoryEntry>()
        var failOnInsert = false

        override suspend fun insert(entry: LanThroughputHistoryEntry) {
            if (failOnInsert) error("disk full")
            inserted += entry
        }

        override fun getRecent(limit: Int): Flow<List<LanThroughputHistoryEntry>> = emptyFlow()
        override fun search(query: String, limit: Int): Flow<List<LanThroughputHistoryEntry>> = emptyFlow()
        override suspend fun getById(id: Long): LanThroughputHistoryEntry? = null
        override suspend fun deleteById(id: Long) = Unit
        override suspend fun deleteOlderThan(before: Long) = Unit
        override suspend fun deleteAll() = Unit
    }

    private val dispatcher = StandardTestDispatcher()
    private lateinit var history: FakeHistoryDao
    private lateinit var runner: FakeRunner
    private lateinit var viewModel: LanThroughputViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        runner = FakeRunner()
        history = FakeHistoryDao()
        viewModel = LanThroughputViewModel(runner, history)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.startWith(host: String = "192.168.1.50") {
        viewModel.setHost(host)
        viewModel.start()
        advanceUntilIdle()
    }

    @Test
    fun `a completed run shows the speed in megabits per second`() = runTest(dispatcher) {
        startWith()
        val run = viewModel.state.value.run as RunState.Done
        assertEquals(187.3, run.megabitsPerSecond, 0.001)
        assertEquals(117_964_800L, run.bytes)
        assertEquals("192.168.1.50", run.host)
    }

    @Test
    fun `the request carries the trimmed host, port, duration and direction`() = runTest(dispatcher) {
        viewModel.setPort("5999")
        viewModel.setSeconds(10)
        viewModel.setDirection(ThroughputDirection.DOWNLOAD)
        startWith("  192.168.1.50 ")
        assertEquals(
            listOf(ThroughputRequest("192.168.1.50", 5999, 10, ThroughputDirection.DOWNLOAD)),
            runner.requests,
        )
    }

    @Test
    fun `an empty or non numeric port reaches the policy as invalid`() = runTest(dispatcher) {
        viewModel.setPort("")
        startWith()
        assertEquals(0, runner.requests.single().port)
    }

    @Test
    fun `port input keeps only digits and at most five of them`() {
        viewModel.setPort("52a0-1999")
        assertEquals("52019", viewModel.state.value.port)
    }

    @Test
    fun `a refusal from the policy is shown with its reason`() = runTest(dispatcher) {
        runner.result = ThroughputResult.Refused(RefusalReason.VPN_ACTIVE)
        startWith()
        assertEquals(RunState.Refused(RefusalReason.VPN_ACTIVE), viewModel.state.value.run)
    }

    @Test
    fun `a busy engine and a failed run map to their states`() = runTest(dispatcher) {
        runner.result = ThroughputResult.Busy
        startWith()
        assertEquals(RunState.Busy, viewModel.state.value.run)

        runner.result = ThroughputResult.Finished(ThroughputOutcome.Failed(103, "Connection refused"))
        viewModel.start()
        advanceUntilIdle()
        assertEquals(RunState.Failed(103), viewModel.state.value.run)
    }

    @Test
    fun `an engine that reports Cancelled maps to Cancelled`() = runTest(dispatcher) {
        runner.result = ThroughputResult.Finished(ThroughputOutcome.Cancelled)
        startWith()
        assertEquals(RunState.Cancelled, viewModel.state.value.run)
    }

    @Test
    fun `cancel stops the run, waits for it and ends in Cancelled`() = runTest(dispatcher) {
        runner.gate = CompletableDeferred()
        startWith()
        assertEquals(RunState.Running, viewModel.state.value.run)

        viewModel.cancel()
        assertEquals(RunState.Stopping, viewModel.state.value.run)
        advanceUntilIdle()

        assertTrue(runner.sawCancellation)
        assertEquals(RunState.Cancelled, viewModel.state.value.run)
        assertTrue(viewModel.state.value.inputsEnabled)
    }

    @Test
    fun `a second start while running is ignored`() = runTest(dispatcher) {
        runner.gate = CompletableDeferred()
        startWith()
        viewModel.start()
        advanceUntilIdle()
        assertEquals(1, runner.requests.size)
    }

    @Test
    fun `inputs are locked while running and while stopping`() = runTest(dispatcher) {
        runner.gate = CompletableDeferred()
        startWith()
        viewModel.setHost("10.0.0.9")
        viewModel.setPort("1")
        viewModel.setSeconds(30)
        viewModel.setDirection(ThroughputDirection.DOWNLOAD)
        val running = viewModel.state.value
        assertEquals("192.168.1.50", running.host)
        assertEquals(LanThroughputUiState.DEFAULT_PORT, running.port)
        assertEquals(LanThroughputUiState.DEFAULT_SECONDS, running.seconds)
        assertEquals(ThroughputDirection.UPLOAD, running.direction)
        assertFalse(running.inputsEnabled)

        viewModel.cancel()
        assertFalse(viewModel.state.value.inputsEnabled)
        advanceUntilIdle()
    }

    @Test
    fun `an unsupported duration is ignored`() {
        viewModel.setSeconds(600)
        assertEquals(LanThroughputUiState.DEFAULT_SECONDS, viewModel.state.value.seconds)
    }

    @Test
    fun `editing an input clears a stale result`() = runTest(dispatcher) {
        startWith()
        assertTrue(viewModel.state.value.run is RunState.Done)
        viewModel.setHost("192.168.1.51")
        assertEquals(RunState.Idle, viewModel.state.value.run)
    }

    @Test
    fun `stopping for background cancels a running test`() = runTest(dispatcher) {
        runner.gate = CompletableDeferred()
        startWith()
        viewModel.stopForBackground()
        advanceUntilIdle()
        assertTrue(runner.sawCancellation)
        assertEquals(RunState.Cancelled, viewModel.state.value.run)
    }

    @Test
    fun `stopping for background leaves a finished result alone`() = runTest(dispatcher) {
        startWith()
        val done = viewModel.state.value.run
        viewModel.stopForBackground()
        advanceUntilIdle()
        assertEquals(done, viewModel.state.value.run)
    }

    @Test
    fun `the host length is bounded`() {
        viewModel.setHost("1".repeat(500))
        assertEquals(64, viewModel.state.value.host.length)
    }

    @Test
    fun `an unsupported device shows the message and never starts a test`() = runTest(dispatcher) {
        val unsupported = FakeRunner(isSupported = false)
        val vm = LanThroughputViewModel(unsupported, history)
        assertEquals(RunState.Unsupported, vm.state.value.run)
        assertFalse(vm.state.value.supported)
        vm.setHost("192.168.1.50")
        vm.start()
        advanceUntilIdle()
        assertEquals(0, unsupported.requests.size)
        assertEquals(RunState.Unsupported, vm.state.value.run)
    }

    @Test
    fun `a completed run is saved with its direction, duration and measurement`() = runTest(dispatcher) {
        viewModel.setPort("5999")
        viewModel.setSeconds(10)
        viewModel.setDirection(ThroughputDirection.DOWNLOAD)
        startWith()
        val saved = history.inserted.single()
        assertEquals("192.168.1.50", saved.host)
        assertEquals(5999, saved.port)
        assertEquals(LanThroughputHistoryEntry.DIRECTION_DOWNLOAD, saved.direction)
        assertEquals(10, saved.requestedSeconds)
        assertEquals(5.04, saved.measuredSeconds, 0.0001)
        assertEquals(117_964_800L, saved.bytes)
        assertEquals(187.3, saved.megabitsPerSecond, 0.001)
    }

    @Test
    fun `cancelled, failed, refused, busy and unsupported runs are never saved`() = runTest(dispatcher) {
        runner.result = ThroughputResult.Finished(ThroughputOutcome.Cancelled)
        startWith()
        runner.result = ThroughputResult.Finished(ThroughputOutcome.Failed(103, "x"))
        viewModel.start(); advanceUntilIdle()
        runner.result = ThroughputResult.Refused(RefusalReason.VPN_ACTIVE)
        viewModel.start(); advanceUntilIdle()
        runner.result = ThroughputResult.Busy
        viewModel.start(); advanceUntilIdle()
        runner.result = ThroughputResult.Unsupported
        viewModel.start(); advanceUntilIdle()
        assertTrue(history.inserted.isEmpty())
    }

    @Test
    fun `a user cancel mid-run saves nothing`() = runTest(dispatcher) {
        runner.gate = CompletableDeferred()
        startWith()
        viewModel.cancel()
        advanceUntilIdle()
        assertTrue(history.inserted.isEmpty())
    }

    @Test
    fun `a failed save still shows the result`() = runTest(dispatcher) {
        history.failOnInsert = true
        startWith()
        assertTrue(viewModel.state.value.run is RunState.Done)
    }
}
