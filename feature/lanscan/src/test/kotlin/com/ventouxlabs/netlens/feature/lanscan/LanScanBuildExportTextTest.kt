package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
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
import com.ventouxlabs.netlens.feature.lanscan.engine.FakeScanLocationProvider
import com.ventouxlabs.netlens.core.data.dao.KnownDeviceDao
import com.ventouxlabs.netlens.core.data.dao.LanScanHistoryDao
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.LanScanHistoryEntry
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.scan.engine.ArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.DeviceFingerprinter
import com.ventouxlabs.netlens.core.scan.engine.LanMdnsScanner
import com.ventouxlabs.netlens.core.scan.engine.NetBiosProber
import com.ventouxlabs.netlens.core.scan.engine.PortFingerprint
import com.ventouxlabs.netlens.core.scan.engine.SubnetScanner
import com.ventouxlabs.netlens.core.scan.engine.SsdpScanner
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.core.scan.NewDeviceNotifier
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.NetBiosInfo
import com.ventouxlabs.netlens.feature.lanscan.model.ScanRangeMode
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanHistoryUiModel
import com.ventouxlabs.netlens.feature.lanscan.model.ScanSnapshotDevice
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.ventouxlabs.netlens.core.scan.model.SsdpDevice
import com.ventouxlabs.netlens.core.scan.engine.FakePortScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.FakeLanMdnsScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeLanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.FakeNetBiosProber
import com.ventouxlabs.netlens.core.scan.engine.FakeSsdpScanner
import com.ventouxlabs.netlens.core.scan.engine.FakeSubnetScanner
import com.ventouxlabs.netlens.core.data.testing.FakeKnownDeviceDao

@OptIn(ExperimentalCoroutinesApi::class)
class LanScanBuildExportTextTest {

    private lateinit var fakeSubnetScanner: FakeSubnetScanner
    private lateinit var fakeSsdpScanner: FakeSsdpScanner
    private lateinit var viewModel: LanScanViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeSubnetScanner = FakeSubnetScanner()
        fakeSsdpScanner = FakeSsdpScanner()
        viewModel = LanScanViewModel(
            discoveryPipeline = enginePipeline(subnetScanner = fakeSubnetScanner, ssdpScanner = fakeSsdpScanner),
            arpTableReader = FakeArpTableReader(),
            fingerprinter = FakeDeviceFingerprinter(),
            portScanner = FakePortScanner(),
            lanNetworkBinder = FakeLanNetworkBinder(),
            interceptionDetector = FakeProbeInterceptionDetector(),
            localNetworkAccess = FakeLocalNetworkAccess(),
            networkInterfaceProvider = FakeNetworkInterfaceProvider(),
            lanScanHistoryDao = FakeLanScanHistoryDao(),
            knownDeviceDao = FakeKnownDeviceDao(),
            deviceInventoryRepository = InventoryFakes().repository(FakeNewDeviceNotifier(), autoMerge = false),
            scanLocationProvider = FakeScanLocationProvider(),
            networkIdentity = FakeNetworkIdentity(),
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `buildExportText formats device list`() = runTest {
        fakeSubnetScanner.devices = listOf(
            LanDevice(ip = "192.168.1.1", hostname = "router.local", latencyMs = 2, macAddress = "AA:BB:CC:DD:EE:FF", vendor = "Cisco"),
            LanDevice(ip = "192.168.1.100", hostname = "desktop-pc", latencyMs = 5),
        )

        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        val text = viewModel.buildExportText()
        assertTrue(text.contains("LAN Scan results (192.168.1.0/24):"))
        assertTrue(text.contains("Devices found: 2"))
        assertTrue(text.contains("192.168.1.1 (router.local)  MAC=AA:BB:CC:DD:EE:FF  Vendor=Cisco  2ms"))
        assertTrue(text.contains("192.168.1.100 (desktop-pc)  5ms"))
    }

    @Test
    fun `a newline in a network-supplied hostname cannot forge an export row`() = runTest {
        // hostname is chosen by the device: mDNS serviceName, NetBIOS name, or SSDP friendlyName.
        // None of those parsers strip inner control characters - .trim() only touches the ends -
        // so a newline reaches this line-oriented export and splits one row into two. The export
        // is a Pro share/copy feature, so the forged row lands in something the user sends on.
        fakeSubnetScanner.devices = listOf(
            LanDevice(
                ip = "192.168.1.9",
                hostname = "nas)\n192.168.1.1 (Router)  Vendor=Cisco",
                latencyMs = 1,
            ),
        )

        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        val text = viewModel.buildExportText()

        assertTrue(text.contains("Devices found: 1"), "one device was scanned")
        // The forged row must not appear as its own line.
        val forged = text.lines().any { it.trim().startsWith("192.168.1.1 (Router)") }
        assertFalse(forged, "hostname newline forged a second device row:\n$text")
    }

    @Test
    fun `a Unicode line separator or bidi override in a hostname cannot forge or reorder an export row`() = runTest {
        // U+2028/U+2029 break lines in many viewers without being C0/C1 controls; RLO reorders the
        // rendered row. Neither may survive into text the user shares.
        val ls = "\u2028"
        val ps = "\u2029"
        val rlo = "\u202E"
        fakeSubnetScanner.devices = listOf(
            LanDevice(
                ip = "192.168.1.9",
                hostname = "nas)" + ls + "192.168.1.1 (Router)" + ps + "Vendor=Cisco" + rlo + "gnp.exe",
                latencyMs = 1,
            ),
        )

        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        val text = viewModel.buildExportText()

        assertTrue(text.contains("Devices found: 1"), "one device was scanned")
        // LS and PS become spaces and the RLO is removed, leaving exactly one row for the device.
        assertTrue(
            text.lines().any { it.trim() == "192.168.1.9 (nas) 192.168.1.1 (Router) Vendor=Ciscognp.exe)  1ms" },
            "expected the single flattened row:\n$text",
        )
        assertFalse(text.lines().any { it.trim().startsWith("192.168.1.1 (Router)") }, "forged row:\n$text")
    }

    @Test
    fun `buildExportText with null hostname and present MAC`() = runTest {
        fakeSubnetScanner.devices = listOf(
            LanDevice(ip = "192.168.1.50", hostname = null, latencyMs = 3, macAddress = "11:22:33:44:55:66"),
        )

        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        val text = viewModel.buildExportText()
        assertTrue(text.contains("Devices found: 1"))
        assertTrue(text.contains("192.168.1.50  MAC=11:22:33:44:55:66  3ms"))
        assertFalse(text.contains("192.168.1.50 ("))
    }

    @Test
    fun `event export includes captured snapshot and optional coordinates`() {
        val event = LanScanHistoryUiModel(
            id = 7,
            timestamp = 1_700_000_000_000,
            subnet = "192.168.1.0/24",
            deviceCount = 1,
            devicesJson = Json.encodeToString(listOf(ScanSnapshotDevice("192.168.1.4", hostname = "router", vendor = "Example"))),
            latitude = 45.5,
            longitude = -73.6,
        )

        val text = viewModel.buildEventExportText(event)

        assertTrue(text.contains("LAN Scan Event"))
        assertTrue(text.contains("Location: 45.5, -73.6"))
        assertTrue(text.contains("192.168.1.4 (router)  Vendor=Example"))
    }

    @Test
    fun `event export retains legacy IP-only history`() {
        val text = viewModel.buildEventExportText(
            LanScanHistoryUiModel(1, 0, "10.0.0.0/24", 1, devicesJson = "[\"10.0.0.1\"]"),
        )

        assertTrue(text.contains("10.0.0.1"))
    }

    @Test
    fun `SSDP modelName is retained on the device and exported with type and OS`() = runTest {
        fakeSsdpScanner.devices = listOf(SsdpDevice(ip = "192.168.1.30", modelName = "Chromecast Ultra"))
        fakeSubnetScanner.devices = listOf(
            LanDevice(ip = "192.168.1.30", latencyMs = 4, deviceType = "Streamer", osGuess = "Cast OS"),
        )

        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        assertEquals("Chromecast Ultra", viewModel.uiState.value.devices.single().model)
        val text = viewModel.buildExportText()
        assertTrue(text.contains("192.168.1.30  Type=Streamer  OS=Cast OS  Model=Chromecast Ultra  4ms"), text)
    }

    @Test
    fun `a hostile model cannot forge a row in the live export or the snapshot export`() = runTest {
        val hostile = "X\nFake Row"
        fakeSubnetScanner.devices = listOf(LanDevice(ip = "192.168.1.31", latencyMs = 1, model = hostile))

        viewModel.onRangeModeChanged(ScanRangeMode.CUSTOM)
        viewModel.onCustomRangeChanged("192.168.1.0/24")
        viewModel.startScan()

        val live = viewModel.buildExportText()
        assertFalse(live.lines().any { it.trim() == "Fake Row" }, live)
        assertTrue(live.contains("Model=X Fake Row"), live)

        val snapshot = viewModel.buildEventExportText(
            LanScanHistoryUiModel(
                id = 1, timestamp = 0, subnet = "192.168.1.0/24", deviceCount = 1,
                devicesJson = Json.encodeToString(listOf(ScanSnapshotDevice("192.168.1.31", model = hostile))),
            ),
        )
        assertFalse(snapshot.lines().any { it.trim() == "Fake Row" }, snapshot)
        assertTrue(snapshot.contains("Model=X Fake Row"), snapshot)
    }

    @Test
    fun `snapshot export includes type OS and model`() {
        val text = viewModel.buildEventExportText(
            LanScanHistoryUiModel(
                id = 1, timestamp = 0, subnet = null, deviceCount = 1,
                devicesJson = Json.encodeToString(
                    listOf(ScanSnapshotDevice("10.0.0.2", deviceType = "TV", osGuess = "Tizen", model = "QN90")),
                ),
            ),
        )

        assertTrue(text.contains("10.0.0.2  Type=TV  OS=Tizen  Model=QN90"), text)
    }

    @Test
    fun `old snapshot JSON without model still deserializes`() {
        val device = Json.decodeFromString<ScanSnapshotDevice>("""{"ip":"10.0.0.3","hostname":"old"}""")

        assertNull(device.model)
        assertEquals("old", device.hostname)
    }
}
