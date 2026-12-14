package com.ventouxlabs.netlens.feature.wifi

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.feature.wifi.model.RefreshStatus
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScanFreshnessScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val network = WifiNetwork("Home", "aa:bb:cc:dd:ee:01", 2437, 6, 20, -45, "WPA2", "")

    @Test
    fun freshResultsShowTheirCaptureTime() {
        show(
            WifiUiState(
                networks = listOf(network),
                refreshStatus = RefreshStatus.SUCCEEDED,
                capturedAtMs = System.currentTimeMillis() - 120_000,
            ),
        )

        rule.onNodeWithText(text(R.string.wifi_refresh_succeeded)).assertIsDisplayed()
        rule.onNodeWithText("(2m ago)", substring = true).assertIsDisplayed()
    }

    @Test
    fun failedRefreshNamesTheResultsAsEarlierOnes() {
        show(
            WifiUiState(
                networks = listOf(network),
                refreshStatus = RefreshStatus.FAILED,
                capturedAtMs = System.currentTimeMillis() - 7_200_000,
            ),
        )

        rule.onNodeWithText(text(R.string.wifi_refresh_failed_earlier)).assertIsDisplayed()
        rule.onNodeWithText("(2h ago)", substring = true).assertIsDisplayed()
    }

    @Test
    fun resultsWithoutACaptureTimeSaySo() {
        show(WifiUiState(networks = listOf(network), refreshStatus = RefreshStatus.SUCCEEDED))

        rule.onNodeWithText(text(R.string.wifi_capture_time_unknown)).assertIsDisplayed()
    }

    @Test
    fun noDataShowsAnEmptyStateThatRetries() {
        var retries = 0
        show(WifiUiState(refreshStatus = RefreshStatus.FAILED)) { retries++ }

        rule.onNodeWithText(text(R.string.wifi_refresh_failed)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.wifi_no_networks)).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.wifi_try_again)).performScrollTo().performClick()
        assertEquals(1, retries)
    }

    @Test
    fun announcesEachStartAndOutcomeIncludingRepeatedFailures() {
        val spoken = mutableListOf<String>()
        var state by mutableStateOf(WifiUiState())
        rule.setContent { RefreshAnnouncer(state) { spoken.add(it) } }

        listOf(
            WifiUiState(refreshStatus = RefreshStatus.RUNNING, refreshId = 1),
            WifiUiState(refreshStatus = RefreshStatus.SUCCEEDED, refreshId = 1),
            // The running state of these two was never drawn, as with a throttled scan.
            WifiUiState(refreshStatus = RefreshStatus.FAILED, refreshId = 2),
            WifiUiState(refreshStatus = RefreshStatus.FAILED, refreshId = 3),
        ).forEach {
            rule.runOnIdle { state = it }
            rule.waitForIdle()
        }

        assertEquals(
            listOf(
                text(R.string.wifi_refresh_running),
                text(R.string.wifi_refresh_succeeded),
                text(R.string.wifi_refresh_failed),
                text(R.string.wifi_refresh_failed),
            ),
            spoken,
        )
    }

    private fun show(state: WifiUiState, onRetry: () -> Unit = {}) {
        rule.setContent {
            WifiContent(
                state = state,
                filteredNetworks = state.networks,
                onBandSelected = {},
                isPro = false,
                onRetry = onRetry,
            )
        }
    }

    private fun text(id: Int): String = ApplicationProvider.getApplicationContext<Context>().getString(id)
}
