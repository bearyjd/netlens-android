package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.scan.engine.FakeArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.FakeLanMdnsScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeLanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.FakeNetBiosProber
import com.ventouxlabs.netlens.core.scan.engine.FakePortScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeSsdpScanner
import com.ventouxlabs.netlens.core.scan.engine.SubnetScanner
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import com.ventouxlabs.netlens.core.data.dao.LanScanInventoryDao
import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanHistoryUiModel
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.scan.network.NetworkSnapshot
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.core.data.testing.FakeKnownDeviceDao
import com.ventouxlabs.netlens.feature.lanscan.engine.FakeScanLocationProvider
import com.ventouxlabs.netlens.feature.lanscan.model.ScanRangeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Which network a foreground scan's sightings are attributed to. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScanNetworkAttributionTest {
    private val fakes = InventoryFakes(FakeKnownDeviceDao())
    private val binder = FakeLanNetworkBinder()
    private var boundAtSnapshot = mutableListOf<Boolean>()

    private val identity = object : FakeNetworkIdentity() {
        override suspend fun snapshot(): NetworkSnapshot {
            boundAtSnapshot += binder.isBound
            return super.snapshot()
        }
    }.apply {
        gatewayMac = "AA:BB:CC:DD:EE:00"; gatewayIp = "192.168.1.1"; subnet = "192.168.1.0/24"; ssid = "Home"
    }

    private var interfaces = emptyList<NetworkInterfaceInfo>()
    private var active = NetworkInterfaceInfo("192.168.1.20", 24, "wlan0", "Wi-Fi", false, "192.168.1.1")
    private var sweepFailure: Throwable? = null
    private val interception = FakeProbeInterceptionDetector()

    private lateinit var viewModel: LanScanViewModel

    private val sweep = object : SubnetScanner {
        override fun scan(subnet: String, prefixLength: Int) = flow {
            emit(LanDevice(ip = "192.168.1.10", macAddress = "00:BB:CC:00:00:01"))
            sweepFailure?.let { throw it }
        }
    }
    private val history = FakeLanScanHistoryDao()
    private val saved = mutableListOf<LanScanInventoryEntry>()
    private val inventories = object : LanScanInventoryDao {
        override fun getAll() = flowOf(emptyList<LanScanInventoryEntry>())
        override suspend fun insert(entry: LanScanInventoryEntry) {
            saved += entry
        }
        override suspend fun deleteById(id: Long) {}
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = LanScanViewModel(
            discoveryPipeline = enginePipeline(subnetScanner = sweep, arpTableReader = FakeArpTableReader()),
            arpTableReader = FakeArpTableReader(),
            fingerprinter = FakeDeviceFingerprinter(),
            portScanner = FakePortScanner(),
            lanNetworkBinder = binder,
            interceptionDetector = interception,
            localNetworkAccess = FakeLocalNetworkAccess(),
            networkInterfaceProvider = object : NetworkInterfaceProvider {
                override fun getNetworkInterfaces() = interfaces
                override fun getActiveNetworkInterface() = active
            },
            lanScanHistoryDao = history,
            knownDeviceDao = fakes.known,
            deviceInventoryRepository = fakes.repository(FakeNewDeviceNotifier(), autoMerge = false),
            scanLocationProvider = FakeScanLocationProvider(),
            networkIdentity = identity,
            lanScanInventoryDao = inventories,
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun sighting() = fakes.sightings.getForDevice(1).single()

    @Test
    fun `a saved scan records its network and that it was whole`() = runTest {
        viewModel.startScan()

        val entry = history.inserted.single()
        assertEquals("gw-mac:aabbccddee00", entry.networkKey)
        assertEquals("Home", entry.networkLabel)
        assertEquals(true, entry.complete)
    }

    @Test
    fun `without a readable gateway MAC a saved scan records the weak key`() = runTest {
        identity.gatewayMac = null
        viewModel.startScan()

        assertTrue(history.inserted.single().networkKey!!.startsWith("l3:"))
    }

    @Test
    fun `an unattributed saved scan has no network and is not whole`() = runTest {
        binder.lanNetworkAvailable = false
        interception.throughVpn = true
        viewModel.startScan()

        val entry = history.inserted.single()
        assertEquals(null, entry.networkKey)
        assertEquals(null, entry.networkLabel)
        assertEquals(false, entry.complete)
    }

    @Test
    fun `promoting an event copies what the scan recorded`() = runTest {
        viewModel.saveEventToInventory(
            LanScanHistoryUiModel(1, 2, "192.168.1.0/24", 1, networkKey = "gw-mac:aa", networkLabel = "Home", complete = true),
        )

        val entry = saved.single()
        assertEquals(listOf("gw-mac:aa", "Home", true), listOf(entry.networkKey, entry.networkLabel, entry.complete))
    }

    @Test
    fun `a failed ping sweep leaves the saved scan not whole`() = runTest {
        sweepFailure = IllegalStateException("socket closed")
        viewModel.startScan()

        assertEquals(false, history.inserted.single().complete)
    }

    @Test
    fun `a range above the sweep limit is not whole`() = runTest {
        active = NetworkInterfaceInfo("192.168.1.20", 21, "wlan0", "Wi-Fi", false, "192.168.1.1")
        identity.subnet = "192.168.0.0/21"
        viewModel.startScan()

        val entry = history.inserted.single()
        assertEquals("gw-mac:aabbccddee00", entry.networkKey)
        assertEquals(false, entry.complete)
    }

    @Test
    fun `an unbound scan is not whole`() = runTest {
        binder.lanNetworkAvailable = false
        viewModel.startScan()

        assertEquals(false, history.inserted.single().complete)
    }

    @Test
    fun `a sweep of another range than the identified network records no key`() = runTest {
        active = NetworkInterfaceInfo("10.55.1.9", 30, "rmnet0", "Mobile", false, null)
        viewModel.startScan()

        val entry = history.inserted.single()
        assertEquals(null, entry.networkKey)
        assertEquals(false, entry.complete)
    }

    @Test
    fun `an automatic scan stores the canonical key and the label`() = runTest {
        viewModel.startScan()

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
        assertEquals("Home", sighting().networkLabel)
    }

    @Test
    fun `a custom range matching no interface is attributed to no network`() = runTest {
        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
        assertTrue(identity.snapshotsTaken.isEmpty())
    }

    @Test
    fun `the identity is read inside the LAN binding, at the start and the end of the scan`() = runTest {
        viewModel.startScan()

        assertEquals(listOf(true, true), boundAtSnapshot)
    }

    @Test
    fun `a scan during which the network changed is attributed to none`() = runTest {
        identity.scriptedSnapshots += NetworkSnapshot("aa:bb:cc:dd:ee:00", "192.168.1.1", "192.168.1.0/24")
        identity.scriptedSnapshots += NetworkSnapshot("10:22:33:44:55:66", "10.0.0.1", "10.0.0.0/24")
        viewModel.startScan()

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `a gateway MAC that only appears during the scan is not a network change`() = runTest {
        identity.scriptedSnapshots += NetworkSnapshot(null, "192.168.1.1", "192.168.1.0/24")
        identity.scriptedSnapshots += NetworkSnapshot("aa:bb:cc:dd:ee:00", "192.168.1.1", "192.168.1.0/24")
        viewModel.startScan()

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
    }

    private val wifi = NetworkInterfaceInfo("192.168.1.20", 24, "wlan0", "Wi-Fi", false, "192.168.1.1")
    private val vpn = NetworkInterfaceInfo("10.8.0.2", 24, "tun0", "VPN", true, null)

    private fun tapChip(cidr: String) {
        viewModel.refreshSuggestedNetworks()
        viewModel.startScanWithCidr(cidr)
    }

    @Test
    fun `a tapped chip for the interface network is attributed with its label`() = runTest {
        interfaces = listOf(wifi, vpn)
        tapChip("192.168.1.0/24")

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
        assertEquals("Home", sighting().networkLabel)
    }

    @Test
    fun `a tapped VPN chip is attributed to none`() = runTest {
        interfaces = listOf(wifi, vpn)
        tapChip("10.8.0.0/24")

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(identity.snapshotsTaken.isEmpty())
    }

    @Test
    fun `a typed range that is not the live LAN network is attributed to none`() = runTest {
        interfaces = listOf(wifi, vpn)
        viewModel.refreshSuggestedNetworks()
        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("172.16.0.0/24")
        viewModel.startScan()

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(identity.snapshotsTaken.isEmpty())
    }

    @Test
    fun `a tapped chip scan during which the network changed is attributed to none`() = runTest {
        interfaces = listOf(wifi)
        identity.scriptedSnapshots += NetworkSnapshot("aa:bb:cc:dd:ee:00", "192.168.1.1", "192.168.1.0/24")
        identity.scriptedSnapshots += NetworkSnapshot("10:22:33:44:55:66", "10.0.0.1", "10.0.0.0/24")
        tapChip("192.168.1.0/24")

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `a chip for a second non-VPN interface that is not the bound LAN is attributed to none`() = runTest {
        val hotspot = NetworkInterfaceInfo("192.168.43.1", 24, "ap0", "Hotspot", false, null)
        interfaces = listOf(wifi, hotspot)
        tapChip("192.168.43.0/24")

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `a stale suggestion whose cidr no longer matches the live network is attributed to none`() = runTest {
        interfaces = listOf(wifi)
        viewModel.refreshSuggestedNetworks()
        identity.subnet = "10.0.0.0/24"
        viewModel.startScanWithCidr("192.168.1.0/24")

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `a chip cidr with host bits set is still attributed when the live subnet matches`() = runTest {
        interfaces = listOf(wifi)
        tapChip("192.168.1.77/24")

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
        assertEquals("Home", sighting().networkLabel)
    }

    @Test
    fun `a typed range equal to the live LAN cidr is attributed by design`() = runTest {
        interfaces = listOf(wifi)
        viewModel.refreshSuggestedNetworks()
        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
    }

    @Test
    fun `an unbound scan that a VPN carries is attributed to none`() = runTest {
        binder.lanNetworkAvailable = false
        interception.throughVpn = true
        viewModel.startScan()

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
        assertTrue(identity.snapshotsTaken.isEmpty())
        assertEquals(
            listOf("192.168.1.1", "192.168.1.127", "192.168.1.254"),
            interception.routeCheckedHosts,
        )
    }

    @Test
    fun `a tapped chip scanned unbound through a VPN is attributed to none`() = runTest {
        binder.lanNetworkAvailable = false
        interception.throughVpn = true
        interfaces = listOf(wifi, vpn)
        tapChip("192.168.1.0/24")

        assertEquals("unknown-network", sighting().networkKey)
        assertTrue(fakes.aliases.all.isEmpty())
    }

    @Test
    fun `an unbound scan that stays off the VPN is still attributed`() = runTest {
        binder.lanNetworkAvailable = false
        viewModel.startScan()

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
    }

    @Test
    fun `a bound scan is attributed without asking about VPN routes`() = runTest {
        interception.throughVpn = true
        viewModel.startScan()

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
        assertTrue(interception.routeCheckedHosts.isEmpty())
    }

    @Test
    fun `an automatic scan with an unrelated suggestion list is still attributed`() = runTest {
        interfaces = listOf(wifi, vpn)
        viewModel.refreshSuggestedNetworks()
        identity.subnet = "10.0.0.0/24"
        viewModel.startScan()

        assertEquals("gw-mac:aabbccddee00", sighting().networkKey)
    }
}
