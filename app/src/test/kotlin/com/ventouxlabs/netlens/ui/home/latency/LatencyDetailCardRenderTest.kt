package com.ventouxlabs.netlens.ui.home.latency

import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/** Composition smoke tests for the latency detail card; no golden images are recorded. */
class LatencyDetailCardRenderTest {

    @get:Rule
    val paparazzi = Paparazzi()

    @Test
    fun `the unavailable state under an answering VPN renders`() {
        paparazzi.snapshot {
            LatencyDetailCard(
                state = LatencyMonitorState(isEnabled = true, isRunning = true, vpnAnswering = true),
                onToggleEnabled = {},
                onConfigure = {},
                onDismissConfig = {},
                onSaveConfig = { _, _ -> },
            )
        }
    }
}
