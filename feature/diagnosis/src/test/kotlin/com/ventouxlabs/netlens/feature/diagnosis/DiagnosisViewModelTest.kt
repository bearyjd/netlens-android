package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiagnosisViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var evidence: DefaultNetworkEvidence = DefaultNetworkEvidence.NoDefaultNetwork
    private var probeResult: DefaultNetworkProbeResult =
        DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.CONNECTED)
    private var probeRuns = 0
    private lateinit var viewModel: DiagnosisViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = DiagnosisViewModel(
            readEvidence = { evidence },
            runProbe = {
                probeRuns++
                probeResult
            },
            io = dispatcher,
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a check reports what Android says and runs no probe`() = runTest {
        viewModel.check()
        assertEquals(DiagnosisState.Finished(DefaultNetworkEvidence.NoDefaultNetwork), viewModel.uiState.value)
        assertEquals(0, probeRuns)
        assertNull(viewModel.endpointResult.value)
    }

    @Test
    fun `the endpoint check runs only when asked and keeps its result`() = runTest {
        viewModel.checkEndpoint()
        assertEquals(1, probeRuns)
        assertEquals(probeResult, viewModel.endpointResult.value)
        assertEquals(false, viewModel.isProbing.value)
    }

    @Test
    fun `a new check clears the endpoint result of the network it left`() = runTest {
        viewModel.check()
        viewModel.checkEndpoint()
        assertEquals(probeResult, viewModel.endpointResult.value)

        evidence = DefaultNetworkEvidence.NoDefaultNetwork
        viewModel.check()

        assertNull(viewModel.endpointResult.value)
        assertEquals(1, probeRuns)
    }
}
