package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.data.dao.LanScanHistoryDao
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.LanScanHistoryEntry
import com.ventouxlabs.netlens.core.data.testing.FakeKnownDeviceDao
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.scan.NewDeviceNotifier
import com.ventouxlabs.netlens.core.scan.engine.FakeArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.FakeLanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.PortScanner
import com.ventouxlabs.netlens.core.scan.engine.SubnetScanner
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.PortResult
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.feature.lanscan.engine.FakeScanLocationProvider
import com.ventouxlabs.netlens.feature.lanscan.model.EmptyScanReason
import com.ventouxlabs.netlens.feature.lanscan.model.ScanRangeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

/**
 * A VPN that answers probes itself makes every address look alive (issue #236). Nothing a scan
 * would find under one is real, so it must not run, and must not reach history or the inventory.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LanScanVpnInterceptionTest {

    private val binder = FakeLanNetworkBinder().apply { lanNetworkAvailable = false }
    private val interception = FakeProbeInterceptionDetector()
    private val sweptSubnets = mutableListOf<String>()
    private val portScannedHosts = mutableListOf<String>()
    private val boundDuringPortScan = mutableListOf<Boolean>()
    private var boundDuringSweep: Boolean? = null

    /** Set to hold a sweep or a port scan in flight until completed. */
    private var sweepGate: CompletableDeferred<Unit>? = null
    private var portScanGate: CompletableDeferred<Unit>? = null
    private val history = mutableListOf<LanScanHistoryEntry>()
    private val notified = mutableListOf<KnownDeviceEntity>()
    private var activeInterface: NetworkInterfaceInfo? = null
    private var interfaces: List<NetworkInterfaceInfo> = emptyList()
    private lateinit var viewModel: LanScanViewModel

    private val wifi = NetworkInterfaceInfo("192.168.1.20", 24, "wlan0", "Wi-Fi", false, isLan = true)
    private val vpn = NetworkInterfaceInfo("10.111.222.1", 24, "tun0", "VPN", true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val sweep = object : SubnetScanner {
            override fun scan(subnet: String, prefixLength: Int): Flow<LanDevice> = flow {
                sweptSubnets.add("$subnet/$prefixLength")
                boundDuringSweep = binder.isBound
                sweepGate?.await()
                emit(LanDevice(ip = "192.168.1.77"))
            }
        }
        val ports = object : PortScanner {
            override fun scan(host: String, ports: List<Int>, timeoutMs: Int): Flow<PortResult> = flow {
                portScannedHosts.add(host)
                boundDuringPortScan.add(binder.isBound)
                portScanGate?.await()
                // Read again after the wait: the binding has to last as long as the probes do.
                boundDuringPortScan.add(binder.isBound)
                // One result per port, as the real scanner reports; the ViewModel batches on that.
                ports.forEach { emit(PortResult(port = it, serviceName = "svc", isOpen = it == 80, latencyMs = 1)) }
            }
        }
        viewModel = LanScanViewModel(
            discoveryPipeline = enginePipeline(subnetScanner = sweep, arpTableReader = FakeArpTableReader()),
            arpTableReader = FakeArpTableReader(),
            fingerprinter = FakeDeviceFingerprinter(),
            portScanner = ports,
            lanNetworkBinder = binder,
            interceptionDetector = interception,
            localNetworkAccess = FakeLocalNetworkAccess(),
            networkInterfaceProvider = object : NetworkInterfaceProvider {
                override fun getNetworkInterfaces() = interfaces
                override fun getActiveNetworkInterface() = activeInterface
            },
            lanScanHistoryDao = object : LanScanHistoryDao by FakeLanScanHistoryDao() {
                override suspend fun insert(entry: LanScanHistoryEntry) { history.add(entry) }
            },
            knownDeviceDao = FakeKnownDeviceDao(),
            deviceInventoryRepository = InventoryFakes().repository(
                object : NewDeviceNotifier {
                    override fun createChannel() {}
                    override fun notifyNew(devices: List<KnownDeviceEntity>) { notified.addAll(devices) }
                },
                autoMerge = false,
            ),
            scanLocationProvider = FakeScanLocationProvider(),
            networkIdentity = FakeNetworkIdentity(),
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun startCustomScan() {
        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()
    }

    @Test
    fun `an intercepted scan probes nothing and says why`() = runTest {
        interception.intercepted = true

        startCustomScan()

        val state = viewModel.uiState.value
        assertTrue(sweptSubnets.isEmpty())
        assertTrue(state.devices.isEmpty())
        assertFalse(state.isScanning)
        assertEquals(EmptyScanReason.VPN_ANSWERING, state.emptyScanReason)
    }

    @Test
    fun `an intercepted scan records no history and adds no devices`() = runTest {
        interception.intercepted = true

        startCustomScan()

        assertTrue(history.isEmpty())
        assertTrue(notified.isEmpty())
    }

    @Test
    fun `a later honest scan runs and clears the notice`() = runTest {
        interception.intercepted = true
        startCustomScan()
        interception.intercepted = false

        viewModel.startScan()

        assertEquals(listOf("192.168.1.0/24"), sweptSubnets)
        assertNull(viewModel.uiState.value.emptyScanReason)
        assertEquals(1, history.size)
    }

    @Test
    fun `an unbound scan checks hosts spread across the range`() = runTest {
        startCustomScan()

        assertEquals(listOf("192.168.1.1", "192.168.1.127", "192.168.1.254"), interception.checkedHosts)
    }

    @Test
    fun `a bound scan runs without asking about interception`() = runTest {
        binder.lanNetworkAvailable = true
        interception.intercepted = true

        startCustomScan()

        assertEquals(true, boundDuringSweep)
        assertTrue(interception.checkedHosts.isEmpty())
        assertTrue(interception.routeCheckedHosts.isEmpty())
        assertNull(viewModel.uiState.value.emptyScanReason)
        assertEquals(1, history.size)
    }

    @Test
    fun `an automatic scan under a VPN scans the local network, not the tunnel`() = runTest {
        activeInterface = vpn
        interfaces = listOf(vpn, wifi)

        viewModel.startScan()

        assertEquals(listOf("192.168.1.20/24"), sweptSubnets)
    }

    @Test
    fun `an automatic scan with only a VPN and no local network still scans the VPN range`() = runTest {
        activeInterface = vpn
        interfaces = listOf(vpn)

        viewModel.startScan()

        assertEquals(listOf("10.111.222.1/24"), sweptSubnets)
    }

    @Test
    fun `an intercepted host port scan probes no port and says why`() = runTest {
        interception.intercepted = true

        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))

        val detail = checkNotNull(viewModel.hostDetail.value)
        assertTrue(portScannedHosts.isEmpty())
        assertTrue(detail.blockedByVpn)
        assertFalse(detail.isScanning)
        assertEquals(listOf("192.168.1.77"), interception.checkedHosts)
    }

    @Test
    fun `a bound host port scan runs without asking, bound until it ends`() = runTest {
        binder.lanNetworkAvailable = true
        interception.intercepted = true
        portScanGate = CompletableDeferred()

        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))
        assertTrue(binder.isBound)
        portScanGate?.complete(Unit)

        val detail = checkNotNull(viewModel.hostDetail.value)
        assertEquals(listOf(true, true), boundDuringPortScan)
        assertTrue(interception.checkedHosts.isEmpty())
        assertFalse(detail.blockedByVpn)
        assertFalse(detail.isScanning)
        assertFalse(binder.isBound)
    }

    @Test
    fun `closing the host detail releases the binding`() = runTest {
        binder.lanNetworkAvailable = true
        portScanGate = CompletableDeferred()
        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))

        viewModel.dismissDetail()

        assertFalse(binder.isBound)
    }

    @Test
    fun `cancelling a host port scan releases the binding`() = runTest {
        binder.lanNetworkAvailable = true
        portScanGate = CompletableDeferred()
        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))

        viewModel.cancelHostScan()

        assertFalse(binder.isBound)
    }

    @Test
    fun `a host port scan that ends during a LAN scan leaves the LAN scan bound`() = runTest {
        binder.lanNetworkAvailable = true
        interception.intercepted = true
        sweepGate = CompletableDeferred()
        startCustomScan()

        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))

        assertEquals(listOf(true, true), boundDuringPortScan)
        assertFalse(checkNotNull(viewModel.hostDetail.value).isScanning)
        assertTrue(viewModel.uiState.value.isScanning)
        assertTrue(binder.isBound)

        sweepGate?.complete(Unit)

        assertFalse(viewModel.uiState.value.isScanning)
        assertEquals(1, history.size)
        assertFalse(binder.isBound)
    }

    @Test
    fun `a LAN scan that ends during a host port scan leaves the port scan bound`() = runTest {
        binder.lanNetworkAvailable = true
        interception.intercepted = true
        sweepGate = CompletableDeferred()
        portScanGate = CompletableDeferred()
        startCustomScan()
        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))

        sweepGate?.complete(Unit)

        assertFalse(viewModel.uiState.value.isScanning)
        assertTrue(checkNotNull(viewModel.hostDetail.value).isScanning)
        assertTrue(binder.isBound)

        portScanGate?.complete(Unit)

        assertEquals(listOf(true, true), boundDuringPortScan)
        assertEquals(1, checkNotNull(viewModel.hostDetail.value).openCount)
        assertFalse(binder.isBound)
    }

    @Test
    fun `a host port scan runs again once the VPN stops answering`() = runTest {
        interception.intercepted = true
        viewModel.selectDevice(LanDevice(ip = "192.168.1.77"))
        interception.intercepted = false

        viewModel.scanHostPorts(listOf(80))

        assertEquals(listOf("192.168.1.77"), portScannedHosts)
        assertFalse(checkNotNull(viewModel.hostDetail.value).blockedByVpn)
    }
}
