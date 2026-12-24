package com.ventouxlabs.netlens.feature.lanthroughput

import app.cash.paparazzi.Paparazzi
import com.ventouxlabs.netlens.core.iperf.RefusalReason
import com.ventouxlabs.netlens.core.iperf.ThroughputDirection
import com.ventouxlabs.netlens.feature.lanthroughput.model.LanThroughputUiState
import com.ventouxlabs.netlens.feature.lanthroughput.model.RunState
import org.junit.Rule
import org.junit.Test

/** Composition smoke tests: they catch Compose errors for each state, not appearance. */
class LanThroughputRenderTest {
    @get:Rule
    val paparazzi = Paparazzi()

    private val filled = LanThroughputUiState(host = "192.168.1.50")

    @Test
    fun `idle form composes`() {
        paparazzi.snapshot { LanThroughputContent(state = LanThroughputUiState()) }
    }

    @Test
    fun `running and stopping compose`() {
        paparazzi.snapshot { LanThroughputContent(state = filled.copy(run = RunState.Running)) }
        paparazzi.snapshot { LanThroughputContent(state = filled.copy(run = RunState.Stopping)) }
    }

    @Test
    fun `the local network notice composes above the form`() {
        paparazzi.snapshot { LanThroughputContent(state = filled.copy(localNetworkBlocked = true)) }
    }

    @Test
    fun `a finished download composes`() {
        val done = RunState.Done(ThroughputDirection.DOWNLOAD, "192.168.1.50", 187.3, 117_964_800, 5.04)
        paparazzi.snapshot { LanThroughputContent(state = filled.copy(direction = ThroughputDirection.DOWNLOAD, run = done)) }
    }

    @Test
    fun `every refusal reason, failure, busy and cancelled compose`() {
        val runs = RefusalReason.entries.map { RunState.Refused(it) } +
            listOf(RunState.Failed(103), RunState.Busy, RunState.Cancelled, RunState.Unsupported)
        for (run in runs) {
            paparazzi.snapshot { LanThroughputContent(state = filled.copy(run = run, supported = run != RunState.Unsupported)) }
        }
    }
}
