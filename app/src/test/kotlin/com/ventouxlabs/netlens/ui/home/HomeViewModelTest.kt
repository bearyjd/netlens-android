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
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val scan =
        LanScanHistoryEntry(timestamp = 1, ssid = null, subnet = "s", deviceCount = 1, devicesJson = "[]")
    private val wifi =
        NetworkInterfaceInfo("192.0.2.2", 24, "wlan0", "Wi-Fi", isVpn = false, isLan = true)
    private val mobile =
        NetworkInterfaceInfo("192.0.2.3", 32, "rmnet0", "Mobile", isVpn = false, isLan = false)

    private val online = MutableStateFlow(true)
    private val scans = MutableStateFlow(emptyList<LanScanHistoryEntry>())

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        history: Flow<List<LanScanHistoryEntry>> = scans,
        active: NetworkInterfaceInfo = wifi,
    ) = HomeViewModel(
        networkMonitor = object : NetworkMonitor {
            override val isOnline: Flow<Boolean> = online
            override val vpnState: Flow<VpnState> = flowOf(VpnState.None)
        },
        networkInterfaceProvider = object : NetworkInterfaceProvider {
            override fun getNetworkInterfaces() = listOf(active)
            override fun getActiveNetworkInterface() = active
        },
        userPreferencesRepository = UserPreferencesRepository(FakeDataStore(), FakeKeyValueStore()),
        lanScanHistoryDao = FakeScans(history),
    )

    /** The view model reads on real IO threads, so "nothing was emitted" needs real time to mean anything. */
    private suspend fun ReceiveTurbine<*>.expectNoEventsAfterSettling() {
        withContext(Dispatchers.Default) { delay(300) }
        expectNoEvents()
    }

    /** The first item may be the initial null or already the suggestion, depending on the IO threads. */
    private suspend fun ReceiveTurbine<ToolDestination?>.awaitLanScanSuggestion() {
        assertEquals(ToolDestination.LanScan, awaitItem() ?: awaitItem())
    }

    @Test
    fun `the suggestion follows scan history and connectivity`() = runTest {
        viewModel().startHere.test {
            awaitLanScanSuggestion()

            scans.value = listOf(scan)
            assertNull(awaitItem())

            online.value = false
            assertEquals(ToolDestination.Diagnosis, awaitItem())

            online.value = true
            assertNull(awaitItem())

            scans.value = emptyList()
            assertEquals(ToolDestination.LanScan, awaitItem())
        }
    }

    @Test
    fun `mobile data never suggests a LAN scan`() = runTest {
        viewModel(active = mobile).startHere.test {
            assertNull(awaitItem())
            expectNoEventsAfterSettling()
        }
    }

    @Test
    fun `an unread history suggests nothing on a LAN and does not hold up Home`() = runTest {
        val viewModel = viewModel(history = flow { awaitCancellation() })

        viewModel.uiState.test {
            while (awaitItem().localIp != wifi.ip) Unit
        }
        viewModel.startHere.test {
            assertNull(awaitItem())
            expectNoEventsAfterSettling()

            online.value = false
            assertEquals(ToolDestination.Diagnosis, awaitItem())
        }
    }

    @Test
    fun `a failing history read suggests nothing on a LAN and does not break Home`() = runTest {
        val viewModel = viewModel(history = flow { error("history unreadable") })

        viewModel.startHere.test {
            assertNull(awaitItem())
            expectNoEventsAfterSettling()

            online.value = false
            assertEquals(ToolDestination.Diagnosis, awaitItem())
        }
        viewModel.uiState.test {
            online.value = true
            while (awaitItem().localIp != wifi.ip) Unit
        }
    }

    @Test
    fun `a suggestion is not shown again after Home stops collecting`() = runTest {
        val viewModel = viewModel()
        viewModel.startHere.test {
            awaitLanScanSuggestion()
        }

        advanceTimeBy(5_001)
        assertNull(viewModel.startHere.value)
        scans.value = listOf(scan)

        viewModel.startHere.test {
            assertNull(awaitItem())
            expectNoEventsAfterSettling()
        }
    }
}

private class FakeScans(private val entries: Flow<List<LanScanHistoryEntry>>) : LanScanHistoryDao {
    override fun getRecent(limit: Int): Flow<List<LanScanHistoryEntry>> = entries.map { it.take(limit) }
    override fun search(query: String, limit: Int): Flow<List<LanScanHistoryEntry>> = entries
    override suspend fun getById(id: Long): LanScanHistoryEntry? = error("Home only reads the latest scan")
    override suspend fun insert(entry: LanScanHistoryEntry) = error("Home only reads")
    override suspend fun deleteById(id: Long) = error("Home only reads")
    override suspend fun deleteOlderThan(before: Long) = error("Home only reads")
    override suspend fun deleteAll() = error("Home only reads")
}
