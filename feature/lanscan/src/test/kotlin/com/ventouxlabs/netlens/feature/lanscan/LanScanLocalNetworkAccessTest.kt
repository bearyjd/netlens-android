package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryEvent
import com.ventouxlabs.netlens.core.scan.engine.FakeArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.FakeDeviceDiscoveryPipeline
import com.ventouxlabs.netlens.core.scan.engine.FakeLanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.PortScanner
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.PortResult
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.core.scan.testing.RecordingNewDeviceNotifier
import com.ventouxlabs.netlens.feature.lanscan.engine.FakeScanLocationProvider
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanTab
import com.ventouxlabs.netlens.feature.lanscan.model.ScanRangeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * With the local network blocked a sweep finds only the phone itself. Such a scan must not run, and
 * nothing of it may reach History, the inventory or the alerts, however it was started.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LanScanLocalNetworkAccessTest {

    private val access = FakeLocalNetworkAccess()
    private val pipeline = FakeDeviceDiscoveryPipeline()
    private val history = FakeLanScanHistoryDao()
    private val inventory = InventoryFakes()
    private val notifier = RecordingNewDeviceNotifier()
    private val networks = FakeNetworkInterfaceProvider()
    private val portScannedHosts = mutableListOf<String>()
    private var duringPortScan: () -> Unit = {}
    private lateinit var viewModel: LanScanViewModel

    private val suggested = "192.168.1.0/24"
    private val device = LanDevice(ip = "192.168.1.7")

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val wifi = NetworkInterfaceInfo("192.168.1.20", 24, "wlan0", "Wi-Fi", isVpn = false, isLan = true)
        networks.interfaces = listOf(wifi)
        networks.active = wifi
        pipeline.events = listOf(DiscoveryEvent.DeviceUpdated(device), DiscoveryEvent.Finished(listOf(device)))
        viewModel = LanScanViewModel(
            discoveryPipeline = pipeline,
            arpTableReader = FakeArpTableReader(),
            fingerprinter = FakeDeviceFingerprinter(),
            portScanner = object : PortScanner {
                override fun scan(host: String, ports: List<Int>, timeoutMs: Int): Flow<PortResult> = flow {
                    portScannedHosts += host
                    duringPortScan()
                    ports.forEach { emit(PortResult(port = it, serviceName = "svc", isOpen = it == 80, latencyMs = 1)) }
                }
            },
            lanNetworkBinder = FakeLanNetworkBinder(),
            networkInterfaceProvider = networks,
            lanScanHistoryDao = history,
            knownDeviceDao = inventory.known,
            deviceInventoryRepository = inventory.repository(notifier, autoMerge = false),
            scanLocationProvider = FakeScanLocationProvider(),
            networkIdentity = FakeNetworkIdentity(),
            interceptionDetector = FakeProbeInterceptionDetector(),
            localNetworkAccess = access,
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun assertNothingSaved() {
        assertTrue(history.inserted.isEmpty())
        assertTrue(inventory.known.getAllDevices().first().isEmpty())
        assertTrue(inventory.known.observeAlerts().first().isEmpty())
        assertTrue(notifier.batches.isEmpty())
    }

    /** Denied: the message instead of a scan. Allowed again: the same action scans and saves. */
    private suspend fun assertBlockedThenWorks(start: () -> Unit) {
        access.denied = true
        start()

        assertTrue(pipeline.requests.isEmpty())
        assertTrue(viewModel.uiState.value.localNetworkBlocked)
        assertEquals(LanScanTab.SCAN, viewModel.uiState.value.selectedTab)
        assertFalse(viewModel.uiState.value.isScanning)
        assertNothingSaved()

        access.denied = false
        start()

        assertEquals(1, pipeline.requests.size)
        assertFalse(viewModel.uiState.value.localNetworkBlocked)
        assertEquals(listOf(device), viewModel.uiState.value.devices)
        assertEquals(1, history.inserted.size)
        assertEquals(1, inventory.known.getAllDevices().first().size)
    }

    @Test
    fun `the scan button on the automatic range`() = runTest {
        assertBlockedThenWorks { viewModel.startScan() }
    }

    @Test
    fun `the scan button on a typed range`() = runTest {
        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged(suggested)
        assertBlockedThenWorks { viewModel.startScan() }
    }

    @Test
    fun `the suggested subnet, tapped or swiped`() = runTest {
        assertBlockedThenWorks {
            viewModel.onRangeModeChanged(ScanRangeMode.AUTO)
            viewModel.onCustomRangeChanged("")
            viewModel.startSmartScan(suggested)
        }
    }

    @Test
    fun `a suggested network chip`() = runTest {
        assertBlockedThenWorks { viewModel.startScanWithCidr(suggested) }
    }

    @Test
    fun `a repeated scan from the History tab`() = runTest {
        assertBlockedThenWorks {
            viewModel.selectTab(LanScanTab.HISTORY)
            viewModel.startScanWithCidr(suggested)
        }
    }

    @Test
    fun `a range filled in by a link, then started`() = runTest {
        viewModel.prefillCidr(suggested)
        assertBlockedThenWorks { viewModel.startScan() }
    }

    @Test
    fun `a blocked start leaves the earlier results on screen`() = runTest {
        viewModel.startScan()
        val before = viewModel.uiState.value
        access.denied = true

        viewModel.startScan()

        assertEquals(before.copy(localNetworkBlocked = true), viewModel.uiState.value)
        assertEquals(1, history.inserted.size)
    }

    @Test
    fun `a scan that loses access part-way is not saved`() = runTest {
        pipeline.onRun = { access.denied = true }

        viewModel.startScan()

        assertTrue(viewModel.uiState.value.localNetworkBlocked)
        assertFalse(viewModel.uiState.value.isScanning)
        assertNothingSaved()
    }

    @Test
    fun `reading the state again clears the message only once access is back`() = runTest {
        access.denied = true
        viewModel.startScan()

        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.uiState.value.localNetworkBlocked)

        access.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.uiState.value.localNetworkBlocked)
        assertTrue(pipeline.requests.isEmpty())
    }

    @Test
    fun `a host's ports are not probed while blocked and can be retried after`() = runTest {
        access.denied = true
        viewModel.selectDevice(device)

        val blocked = checkNotNull(viewModel.hostDetail.value)
        assertTrue(portScannedHosts.isEmpty())
        assertTrue(blocked.localNetworkBlocked)
        assertFalse(blocked.isScanning)

        access.denied = false
        viewModel.refreshLocalNetworkAccess()
        val allowed = checkNotNull(viewModel.hostDetail.value)
        assertFalse(allowed.localNetworkBlocked)
        assertEquals(PortScanAction.RETRY, portScanAction(allowed))

        viewModel.scanHostPorts(listOf(80))
        val scanned = checkNotNull(viewModel.hostDetail.value)
        assertEquals(1, scanned.openCount)
        assertEquals(PortScanAction.RESCAN, portScanAction(scanned))
    }

    @Test
    fun `a port scan that loses access part-way reports no closed ports`() = runTest {
        duringPortScan = { access.denied = true }

        viewModel.selectDevice(device)

        val detail = checkNotNull(viewModel.hostDetail.value)
        assertTrue(detail.localNetworkBlocked)
        assertTrue(detail.portResults.isEmpty())
        assertEquals(0, detail.openCount)
    }
}
