package com.ventouxlabs.netlens.ui.home

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.ventouxlabs.netlens.core.data.dao.LanScanHistoryDao
import com.ventouxlabs.netlens.core.data.model.LanScanHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.testing.FakeDataStore
import com.ventouxlabs.netlens.core.data.testing.FakeKeyValueStore
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.network.NetworkMonitor
import com.ventouxlabs.netlens.core.network.VpnState
import com.ventouxlabs.netlens.navigation.ToolDestination
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val online = MutableStateFlow(true)
    private val scans = MutableStateFlow(emptyList<LanScanHistoryEntry>())

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = HomeViewModel(
        networkMonitor = object : NetworkMonitor {
            override val isOnline: Flow<Boolean> = online
            override val vpnState: Flow<VpnState> = flowOf(VpnState.None)
        },
        networkInterfaceProvider = object : NetworkInterfaceProvider {
            private val wifi =
                NetworkInterfaceInfo("192.0.2.2", 24, "wlan0", "Wi-Fi", isVpn = false, isLan = true)

            override fun getNetworkInterfaces() = listOf(wifi)
            override fun getActiveNetworkInterface() = wifi
        },
        userPreferencesRepository = UserPreferencesRepository(FakeDataStore(), FakeKeyValueStore()),
        lanScanHistoryDao = FakeScans(scans),
    )

    private suspend fun ReceiveTurbine<HomeUiState>.awaitSuggestion(tool: ToolDestination?) {
        while (awaitItem().startHere != tool) Unit
    }

    @Test
    fun `the suggestion follows saved scans and connectivity`() = runTest {
        viewModel().uiState.test {
            assertNull(awaitItem().startHere)
            awaitSuggestion(ToolDestination.LanScan)

            scans.value = listOf(
                LanScanHistoryEntry(timestamp = 1, ssid = null, subnet = "s", deviceCount = 1, devicesJson = "[]"),
            )
            awaitSuggestion(null)

            online.value = false
            awaitSuggestion(ToolDestination.Diagnosis)

            online.value = true
            awaitSuggestion(null)

            scans.value = emptyList()
            awaitSuggestion(ToolDestination.LanScan)
        }
    }
}

private class FakeScans(private val entries: MutableStateFlow<List<LanScanHistoryEntry>>) : LanScanHistoryDao {
    override fun getRecent(limit: Int): Flow<List<LanScanHistoryEntry>> = entries.map { it.take(limit) }
    override fun search(query: String, limit: Int): Flow<List<LanScanHistoryEntry>> = entries
    override suspend fun getById(id: Long): LanScanHistoryEntry? = entries.value.find { it.id == id }
    override suspend fun insert(entry: LanScanHistoryEntry) = error("Home only reads")
    override suspend fun deleteById(id: Long) = error("Home only reads")
    override suspend fun deleteOlderThan(before: Long) = error("Home only reads")
    override suspend fun deleteAll() = error("Home only reads")
}
