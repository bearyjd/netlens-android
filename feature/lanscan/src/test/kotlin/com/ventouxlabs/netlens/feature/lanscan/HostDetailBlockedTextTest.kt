package com.ventouxlabs.netlens.feature.lanscan

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.feature.lanscan.model.HostDetailState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sheet must not say a port scan is starting when it was blocked and only a retry will run it. */
@RunWith(RobolectricTestRunner::class)
// Tall enough to compose every row: the default screen leaves the text under the notice out of the lazy list.
@Config(qualifiers = "w411dp-h891dp")
class HostDetailBlockedTextTest {
    @get:Rule
    val rule = createComposeRule()

    private val initial = HostDetailState(device = LanDevice(ip = "192.168.1.10"))

    private fun assertShown(state: HostDetailState, notice: Int, retry: Int, starting: Int) {
        rule.setContent {
            HostDetailSheet(
                state = state,
                onDismiss = {},
                onScanPorts = {},
                onCancelScan = {},
                onNavigateToTool = { _, _ -> },
                onShareJson = null,
                onOpenService = {},
            )
        }
        assertCount(com.ventouxlabs.netlens.core.ui.R.string.local_network_blocked_title, notice)
        assertCount(R.string.lanscan_port_scan_retry, retry)
        assertCount(R.string.lanscan_port_scan_starting, starting)
    }

    private fun assertCount(text: Int, count: Int) {
        rule.onAllNodesWithText(ApplicationProvider.getApplicationContext<Context>().getString(text))
            .assertCountEquals(count)
    }

    @Test
    fun aBlockedPortScanShowsTheNoticeAndNoStartingText() =
        assertShown(initial.copy(localNetworkBlocked = true, canRetry = true), notice = 1, retry = 1, starting = 0)

    @Test
    fun onceAccessIsBackOnlyTheRetryIsLeft() =
        assertShown(initial.copy(canRetry = true), notice = 0, retry = 1, starting = 0)

    @Test
    fun aPortScanAboutToRunStillSaysItIsStarting() =
        assertShown(initial, notice = 0, retry = 0, starting = 1)
}
