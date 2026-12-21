package com.ventouxlabs.netlens.feature.wifi

import androidx.compose.ui.test.junit4.createComposeRule
import com.ventouxlabs.netlens.feature.wifi.model.ConnectedWifiInfo
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Builds both exports from the real string resources. aapt collapses unquoted whitespace, so only
 * this can tell that the column spacing survives.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExportTextResourcesTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var networkLabels: WifiExportLabels
    private lateinit var surveyLabels: SurveyExportLabels

    @Before
    fun setUp() {
        rule.setContent {
            networkLabels = wifiExportLabels()
            surveyLabels = surveyExportLabels()
        }
        rule.waitForIdle()
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun networkExportReadsAsBefore() = runTest {
        val scanner = FakeWifiScanner().apply {
            scanResults = listOf(WifiNetwork("Home", "aa:bb:cc:dd:ee:01", 2437, 6, 20, -45, "WPA2", ""))
            connectedInfo = ConnectedWifiInfo("Home", "aa:bb:cc:dd:ee:01", 144, 2437, -45, null)
            capturedAtMs = null
        }
        val viewModel = WifiViewModel(scanner)
        viewModel.onPermissionResult(true)
        scanner.emitScanResults()
        advanceUntilIdle()

        assertEquals(
            listOf(
                "WiFi Analyzer Results:",
                "Connected: \u2068Home\u2069 (-45dBm, 144Mbps)",
                "Networks found: 1",
                "Captured: time unknown",
                "--- 2.4 GHz ---",
                "\u2068Home\u2069  Ch 6  -45dBm  WPA2",
            ),
            viewModel.buildExportText(networkLabels).lines(),
        )
    }

    @Test
    fun surveyExportReadsAsBefore() = runTest {
        val sampler = FakeWifiSignalSampler()
        val viewModel = WifiSurveyViewModel(sampler, InMemoryWifiSurveyDao(), CoroutineScope(UnconfinedTestDispatcher()))
        sampler.emit(-50)
        viewModel.startSurvey("Home")
        viewModel.onLabelChanged("Garage")
        viewModel.capturePoint()
        sampler.emitBurst(WifiSurveyViewModel.CAPTURE_SAMPLE_TARGET, rssi = -85, bssid = "aa:bb:cc:dd:ee:01")
        advanceUntilIdle()
        val point = viewModel.state.value.points.single()
        viewModel.stopSurvey()

        assertEquals(
            listOf(
                "Wi-Fi coverage survey: Home",
                "Points: 1",
                "Weak spots (1): Garage",
                "Garage  -85 dBm  (min -85 / max -85, 8 samples)  " +
                    "Ch ${point.channel}  ${point.linkSpeedMbps} Mbps  AP ee:01",
            ),
            viewModel.buildExportText(surveyLabels).lines(),
        )
    }
}
