package com.ventouxlabs.netlens.feature.lanthroughput

import com.ventouxlabs.netlens.core.iperf.RefusalReason
import com.ventouxlabs.netlens.core.iperf.ThroughputResult
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.feature.lanthroughput.model.RunState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class LanThroughputLocalNetworkAccessTest {

    private val dispatcher = StandardTestDispatcher()
    private val runner = FakeRunner()
    private val history = FakeHistoryDao()
    private val access = FakeLocalNetworkAccess()
    private lateinit var viewModel: LanThroughputViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = LanThroughputViewModel(runner, history, access)
        viewModel.setHost("192.168.1.50")
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.start() {
        viewModel.start()
        advanceUntilIdle()
    }

    @Test
    fun `while blocked no run starts, nothing is saved and the block is shown`() = runTest(dispatcher) {
        access.denied = true

        start()

        assertTrue(runner.requests.isEmpty())
        assertTrue(history.inserted.isEmpty())
        assertTrue(viewModel.state.value.localNetworkBlocked)
        assertEquals(RunState.Idle, viewModel.state.value.run)
        assertTrue(viewModel.state.value.inputsEnabled)
    }

    @Test
    fun `the notice takes the place of an earlier result`() = runTest(dispatcher) {
        start()

        access.denied = true
        start()

        assertEquals(RunState.Idle, viewModel.state.value.run)
        assertEquals(1, runner.requests.size)
    }

    @Test
    fun `access returning clears the notice and allows a run`() = runTest(dispatcher) {
        access.denied = true
        start()

        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.state.value.localNetworkBlocked)

        access.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.state.value.localNetworkBlocked)

        start()
        assertTrue(viewModel.state.value.run is RunState.Done)
        assertEquals(1, history.inserted.size)
    }

    @Test
    fun `a run that lost access is not shown or saved`() = runTest(dispatcher) {
        runner.gate = CompletableDeferred()
        start()

        access.denied = true
        runner.gate?.complete(Unit)
        advanceUntilIdle()

        assertTrue(history.inserted.isEmpty())
        assertTrue(viewModel.state.value.localNetworkBlocked)
        assertEquals(RunState.Idle, viewModel.state.value.run)
    }

    @Test
    fun `while allowed the engine's refusals are shown as before`() = runTest(dispatcher) {
        runner.result = ThroughputResult.Refused(RefusalReason.VPN_ACTIVE)

        start()

        assertEquals(RunState.Refused(RefusalReason.VPN_ACTIVE), viewModel.state.value.run)
        assertFalse(viewModel.state.value.localNetworkBlocked)
    }
}
