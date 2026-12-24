package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.data.testing.FakeKnownDeviceDao
import com.ventouxlabs.netlens.core.scan.engine.FakeArpTableReader
import com.ventouxlabs.netlens.core.scan.engine.FakeLanNetworkBinder
import com.ventouxlabs.netlens.core.scan.engine.FakePortScanner
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * A CIDR arriving through the exported `netlens://feature/scan?...` deep link must only prefill
 * the range field. Sweeping an arbitrary range on another app's say-so needs the user's tap.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LanScanPrefillCidrTest {

    private val binder = FakeLanNetworkBinder()
    private val networks = FakeNetworkInterfaceProvider()
    private val lan = NetworkInterfaceInfo("192.168.24.81", 24, "wlan0", "Wi-Fi", isVpn = false, isLan = true)
    private lateinit var viewModel: LanScanViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = LanScanViewModel(
            discoveryPipeline = enginePipeline(arpTableReader = FakeArpTableReader()),
            arpTableReader = FakeArpTableReader(),
            fingerprinter = FakeDeviceFingerprinter(),
            portScanner = FakePortScanner(),
            lanNetworkBinder = binder,
            interceptionDetector = FakeProbeInterceptionDetector(),
            localNetworkAccess = FakeLocalNetworkAccess(),
            networkInterfaceProvider = networks,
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
    fun `prefilling a valid cidr fills the field without starting a scan`() = runTest {
        viewModel.prefillCidr("10.1.2.0/24")

        val state = viewModel.uiState.value
        assertEquals(ScanRangeMode.CUSTOM, state.rangeMode)
        assertEquals("10.1.2.0/24", state.customRange)
        assertFalse(state.isScanning)
        assertEquals(0, binder.bindCount)
    }

    @Test
    fun `prefilling an invalid cidr leaves the field untouched`() = runTest {
        val before = viewModel.uiState.value.customRange
        viewModel.prefillCidr("10.0.0.0/8")

        assertEquals(before, viewModel.uiState.value.customRange)
        assertEquals(0, binder.bindCount)
    }

    @Test
    fun `a LAN suggestion is normalized and only fills the scan range on user action`() = runTest {
        networks.active = lan
        viewModel.refreshSuggestedNetworks()
        assertEquals("192.168.24.0/24", viewModel.uiState.value.smartScanRange)
        assertEquals("", viewModel.uiState.value.customRange)
        assertEquals(0, binder.bindCount)

        viewModel.startSmartScan("192.168.24.0/24")
        assertEquals("192.168.24.0/24", viewModel.uiState.value.customRange)
        assertEquals("192.168.24.0/24", viewModel.uiState.value.subnetInfo)
    }

    @Test
    fun `a VPN uses the physical LAN if present and never suggests a VPN-only or oversized range`() = runTest {
        networks.active = lan.copy(ip = "100.111.16.2", isVpn = true, isLan = false)
        networks.interfaces = listOf(lan)
        viewModel.refreshSuggestedNetworks()
        assertEquals("192.168.24.0/24", viewModel.uiState.value.smartScanRange)

        networks.interfaces = emptyList()
        viewModel.refreshSuggestedNetworks()
        assertNull(viewModel.uiState.value.smartScanRange)
        networks.interfaces = listOf(lan.copy(prefixLength = 21))
        viewModel.refreshSuggestedNetworks()
        assertNull(viewModel.uiState.value.smartScanRange)
        assertEquals(0, binder.bindCount)
    }

    @Test
    fun `an outdated suggestion refreshes instead of starting a different scan`() = runTest {
        networks.active = lan
        viewModel.refreshSuggestedNetworks()
        networks.active = lan.copy(ip = "192.168.25.81")

        viewModel.startSmartScan("192.168.24.0/24")
        assertEquals("192.168.25.0/24", viewModel.uiState.value.smartScanRange)
        assertTrue(viewModel.uiState.value.smartScanRangeChanged)
        assertEquals(0, binder.bindCount)
    }

    @Test
    fun `smart scan does not overwrite a manually supplied range`() = runTest {
        networks.active = lan
        viewModel.refreshSuggestedNetworks()
        viewModel.prefillCidr("10.1.2.0/24")

        viewModel.startSmartScan("192.168.24.0/24")
        assertEquals("10.1.2.0/24", viewModel.uiState.value.customRange)
        assertEquals(0, binder.bindCount)
    }
}
