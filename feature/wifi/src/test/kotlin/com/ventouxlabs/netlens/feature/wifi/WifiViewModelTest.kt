package com.ventouxlabs.netlens.feature.wifi

import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import com.ventouxlabs.netlens.feature.wifi.engine.WifiScanner
import com.ventouxlabs.netlens.feature.wifi.model.ConnectedWifiInfo
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.RefreshStatus
import com.ventouxlabs.netlens.feature.wifi.model.WifiScanSnapshot

class FakeWifiScanner : WifiScanner {

    var scanResults: List<WifiNetwork> = emptyList()
    var connectedInfo: ConnectedWifiInfo? = null
    var capturedAtMs: Long? = 1_000L
    val scanFlow = MutableSharedFlow<WifiScanSnapshot>()

    override fun scan(): Flow<WifiScanSnapshot> = scanFlow

    override fun observeConnected(): Flow<ConnectedWifiInfo?> = flowOf(connectedInfo)

    suspend fun emitScanResults(refreshed: Boolean = true) {
        scanFlow.emit(WifiScanSnapshot(scanResults, capturedAtMs, refreshed))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WifiViewModelTest {

    private lateinit var fakeScanner: FakeWifiScanner
    private lateinit var viewModel: WifiViewModel

    private val labels = WifiExportLabels(
        captured = "Captured: %1\$s",
        timeUnknown = "time unknown",
        earlierResults = "Earlier results",
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeScanner = FakeWifiScanner()
        viewModel = WifiViewModel(fakeScanner)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has empty networks`() = runTest {
        viewModel.state.test {
            val state = awaitItem()
            assertEquals(emptyList<WifiNetwork>(), state.networks)
            assertNull(state.connectedInfo)
            assertFalse(state.isScanning)
            assertEquals(RefreshStatus.IDLE, state.refreshStatus)
            assertNull(state.capturedAtMs)
            assertEquals(WifiBand.ALL, state.selectedBand)
            assertFalse(state.permissionGranted)
        }
    }

    @Test
    fun `onPermissionResult updates permission state`() = runTest {
        viewModel.state.test {
            awaitItem() // initial
            viewModel.onPermissionResult(true)
            val state = awaitItem()
            assertTrue(state.permissionGranted)
            // onPermissionResult(true) also triggers startScan(), consume that event
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `scan does not start without permission`() = runTest {
        viewModel.state.test {
            awaitItem() // initial
            viewModel.startScan()
            expectNoEvents()
        }
    }

    @Test
    fun `scan populates networks`() = runTest {
        val networks = listOf(
            testNetwork("Network1", "aa:bb:cc:dd:ee:01", 2437, -45),
            testNetwork("Network2", "aa:bb:cc:dd:ee:02", 5180, -65),
        )
        fakeScanner.scanResults = networks

        viewModel.onPermissionResult(true)

        viewModel.state.test {
            // We may get intermediate states; skip to find the scanning=true state
            var found = false
            while (!found) {
                val s = awaitItem()
                if (s.isScanning) {
                    found = true
                }
            }

            emit()

            // Wait for the state with networks
            var finalState = awaitItem()
            while (finalState.networks.isEmpty()) {
                finalState = awaitItem()
            }
            assertEquals(2, finalState.networks.size)
            assertFalse(finalState.isScanning)
        }
    }

    @Test
    fun `onBandSelected updates selected band`() = runTest {
        viewModel.state.test {
            awaitItem() // initial
            viewModel.onBandSelected(WifiBand.FIVE_GHZ)
            assertEquals(WifiBand.FIVE_GHZ, awaitItem().selectedBand)
        }
    }

    @Test
    fun `band filter works correctly`() = runTest {
        val networks = listOf(
            testNetwork("Net2G", "aa:bb:cc:dd:ee:01", 2437, -45),
            testNetwork("Net5G", "aa:bb:cc:dd:ee:02", 5180, -65),
        )
        fakeScanner.scanResults = networks
        viewModel.onPermissionResult(true)
        emit()

        // Wait for networks to populate
        viewModel.state.test {
            var s = awaitItem()
            while (s.networks.isEmpty()) {
                s = awaitItem()
            }
        }

        viewModel.onBandSelected(WifiBand.TWO_GHZ)
        val filtered = viewModel.filteredNetworks()
        assertEquals(1, filtered.size)
        assertEquals("Net2G", filtered[0].ssid)

        viewModel.onBandSelected(WifiBand.FIVE_GHZ)
        val filtered5 = viewModel.filteredNetworks()
        assertEquals(1, filtered5.size)
        assertEquals("Net5G", filtered5[0].ssid)

        viewModel.onBandSelected(WifiBand.ALL)
        val filteredAll = viewModel.filteredNetworks()
        assertEquals(2, filteredAll.size)
    }

    @Test
    fun `buildExportText formats correctly`() = runTest {
        val networks = listOf(
            testNetwork("MyWifi", "aa:bb:cc:dd:ee:01", 2437, -45),
            testNetwork("Office5G", "aa:bb:cc:dd:ee:02", 5180, -65),
        )
        fakeScanner.scanResults = networks
        fakeScanner.connectedInfo = ConnectedWifiInfo(
            ssid = "MyWifi",
            bssid = "aa:bb:cc:dd:ee:01",
            linkSpeedMbps = 144,
            frequency = 2437,
            rssi = -45,
            ipAddress = "192.168.1.100",
        )
        viewModel.onPermissionResult(true)
        emit()

        viewModel.state.test {
            var s = awaitItem()
            while (s.networks.isEmpty()) {
                s = awaitItem()
            }
        }

        val text = viewModel.buildExportText(labels)
        assertTrue(text.contains("WiFi Analyzer Results:"))
        assertTrue(text.contains("Connected: MyWifi (-45dBm, 144Mbps)"))
        assertTrue(text.contains("Networks found: 2"))
        assertTrue(text.contains("--- 2.4 GHz ---"))
        assertTrue(text.contains("MyWifi  Ch 6  -45dBm  WPA2"))
        assertTrue(text.contains("--- 5 GHz ---"))
        assertTrue(text.contains("Office5G  Ch 36  -65dBm  WPA2"))
    }

    @Test
    fun `buildExportText with no results shows zero count`() {
        val text = viewModel.buildExportText(labels)
        assertTrue(text.contains("Networks found: 0"))
    }

    @Test
    fun `successful refresh shows results with the capture time the scanner reported`() = runTest {
        fakeScanner.scanResults = listOf(testNetwork("Home", "aa:bb:cc:dd:ee:01", 2437, -45))
        fakeScanner.capturedAtMs = 5_000L

        viewModel.onPermissionResult(true)
        assertEquals(RefreshStatus.RUNNING, viewModel.state.value.refreshStatus)
        emit()

        val state = viewModel.state.value
        assertEquals(RefreshStatus.SUCCEEDED, state.refreshStatus)
        assertEquals(5_000L, state.capturedAtMs)
        assertFalse(state.showsEarlierResults)
        assertFalse(viewModel.buildExportText(labels).contains("Earlier results"))
    }

    @Test
    fun `unknown capture time stays unknown`() = runTest {
        fakeScanner.scanResults = listOf(testNetwork("Home", "aa:bb:cc:dd:ee:01", 2437, -45))
        fakeScanner.capturedAtMs = null

        viewModel.onPermissionResult(true)
        emit()

        assertNull(viewModel.state.value.capturedAtMs)
        assertTrue(viewModel.buildExportText(labels).contains("Captured: time unknown"))
    }

    @Test
    fun `failed refresh keeps earlier results and their capture time`() = runTest {
        fakeScanner.scanResults = listOf(testNetwork("Home", "aa:bb:cc:dd:ee:01", 2437, -45))
        fakeScanner.capturedAtMs = 5_000L
        viewModel.onPermissionResult(true)
        emit()

        viewModel.startScan()
        assertTrue(viewModel.state.value.showsEarlierResults)
        fakeScanner.scanResults = listOf(testNetwork("Cache", "aa:bb:cc:dd:ee:02", 5180, -60))
        fakeScanner.capturedAtMs = 9_000L
        emit(refreshed = false)

        val failed = viewModel.state.value
        assertEquals(RefreshStatus.FAILED, failed.refreshStatus)
        assertEquals(listOf("Home"), failed.networks.map { it.ssid })
        assertEquals(5_000L, failed.capturedAtMs)
        assertTrue(failed.showsEarlierResults)
        assertTrue(viewModel.buildExportText(labels).contains("Earlier results"))

        viewModel.startScan()
        emit()

        val recovered = viewModel.state.value
        assertEquals(RefreshStatus.SUCCEEDED, recovered.refreshStatus)
        assertEquals(listOf("Cache"), recovered.networks.map { it.ssid })
        assertEquals(9_000L, recovered.capturedAtMs)
        assertEquals(3, recovered.refreshId)
        assertEquals(1, fakeScanner.scanFlow.subscriptionCount.value)
    }

    @Test
    fun `failed first refresh shows the cache as earlier results`() = runTest {
        fakeScanner.scanResults = listOf(testNetwork("Cache", "aa:bb:cc:dd:ee:01", 2437, -45))
        fakeScanner.capturedAtMs = 2_000L
        viewModel.onPermissionResult(true)
        emit(refreshed = false)

        val state = viewModel.state.value
        assertEquals(RefreshStatus.FAILED, state.refreshStatus)
        assertEquals(2_000L, state.capturedAtMs)
        assertTrue(state.showsEarlierResults)
    }

    @Test
    fun `failed refresh with no data leaves the list empty`() = runTest {
        fakeScanner.capturedAtMs = null
        viewModel.onPermissionResult(true)
        emit(refreshed = false)

        val state = viewModel.state.value
        assertEquals(RefreshStatus.FAILED, state.refreshStatus)
        assertTrue(state.networks.isEmpty())
        assertFalse(state.showsEarlierResults)
    }

    @Test
    fun `unsolicited failed scan does not undo a successful refresh`() = runTest {
        fakeScanner.scanResults = listOf(testNetwork("Home", "aa:bb:cc:dd:ee:01", 2437, -45))
        viewModel.onPermissionResult(true)
        emit()
        emit(refreshed = false)

        assertEquals(RefreshStatus.SUCCEEDED, viewModel.state.value.refreshStatus)
    }

    @Test
    fun `scanner error reports a failed refresh`() = runTest {
        val throwing = object : WifiScanner {
            override fun scan(): Flow<WifiScanSnapshot> = flow { throw IllegalStateException("boom") }
            override fun observeConnected(): Flow<ConnectedWifiInfo?> = flowOf(null)
        }
        val failing = WifiViewModel(throwing)
        failing.onPermissionResult(true)
        advanceUntilIdle()

        assertEquals(RefreshStatus.FAILED, failing.state.value.refreshStatus)
    }

    @Test
    fun `every refused attempt is visibly running before it fails again`() = runTest {
        val refusing = object : WifiScanner {
            override fun scan(): Flow<WifiScanSnapshot> =
                flowOf(WifiScanSnapshot(emptyList(), capturedAtMs = null, refreshed = false))
            override fun observeConnected(): Flow<ConnectedWifiInfo?> = flowOf(null)
        }
        assertEveryAttemptRegisters(WifiViewModel(refusing))
    }

    @Test
    fun `every attempt that throws is visibly running before it fails again`() = runTest {
        val throwing = object : WifiScanner {
            override fun scan(): Flow<WifiScanSnapshot> = flow { throw IllegalStateException("boom") }
            override fun observeConnected(): Flow<ConnectedWifiInfo?> = flowOf(null)
        }
        assertEveryAttemptRegisters(WifiViewModel(throwing))
    }

    private fun TestScope.assertEveryAttemptRegisters(model: WifiViewModel) {
        model.onPermissionResult(true)
        advanceUntilIdle()

        repeat(2) {
            assertEquals(RefreshStatus.FAILED, model.state.value.refreshStatus)
            model.startScan()
            advanceTimeBy(WifiViewModel.MIN_RUNNING_MS - 1)
            runCurrent()
            assertEquals(RefreshStatus.RUNNING, model.state.value.refreshStatus)
            advanceUntilIdle()
        }
        assertEquals(RefreshStatus.FAILED, model.state.value.refreshStatus)
        assertEquals(3, model.state.value.refreshId)
    }

    @Test
    fun `buildExportText keeps a hostile SSID on its own row`() = runTest {
        fakeScanner.scanResults = listOf(
            testNetwork("two\nrows", "aa:bb:cc:dd:ee:01", 2437, -45),
            testNetwork("five\r\nrows", "aa:bb:cc:dd:ee:02", 5180, -50),
            testNetwork("six\u2028rows", "aa:bb:cc:dd:ee:03", 5975, -55),
            testNetwork("\u200B", "aa:bb:cc:dd:ee:04", 2462, -60),
        )
        fakeScanner.connectedInfo = ConnectedWifiInfo(
            ssid = "home\nrows",
            bssid = "aa:bb:cc:dd:ee:01",
            linkSpeedMbps = 144,
            frequency = 2437,
            rssi = -45,
            ipAddress = null,
        )
        viewModel.onPermissionResult(true)
        emit()

        val lines = viewModel.buildExportText(labels).lines()

        assertTrue(lines.any { it.startsWith("Connected: home rows (") })
        assertTrue(lines.any { it.startsWith("two rows  Ch ") })
        assertTrue(lines.any { it.startsWith("five rows  Ch ") })
        assertTrue(lines.any { it.startsWith("six rows  Ch ") })
        assertTrue(lines.any { it.startsWith("(hidden)  Ch ") })
    }

    /** Publishes a scan answer and lets the minimum running time pass. */
    private suspend fun TestScope.emit(refreshed: Boolean = true) {
        fakeScanner.emitScanResults(refreshed)
        advanceUntilIdle()
    }

    private fun testNetwork(
        ssid: String,
        bssid: String,
        frequency: Int,
        level: Int,
    ): WifiNetwork {
        val channel = com.ventouxlabs.netlens.feature.wifi.engine.ChannelCalculator.frequencyToChannel(frequency)
        return WifiNetwork(
            ssid = ssid,
            bssid = bssid,
            frequency = frequency,
            channelNumber = channel,
            channelWidth = 20,
            level = level,
            security = "WPA2",
            capabilities = "[WPA2-PSK]",
        )
    }
}
