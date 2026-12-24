package com.ventouxlabs.netlens.feature.mdns

import com.ventouxlabs.netlens.core.data.dao.MdnsHistoryDao
import com.ventouxlabs.netlens.core.data.model.MdnsHistoryEntry
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.feature.mdns.engine.MdnsScanner
import com.ventouxlabs.netlens.feature.mdns.model.MdnsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MdnsLocalNetworkAccessTest {

    /** Counts discoveries: on a blocked Android 17 phone each one opens a system device picker. */
    private class CountingScanner : MdnsScanner {
        val started = mutableListOf<String>()
        val services = MutableSharedFlow<MdnsService>(extraBufferCapacity = 8)

        override fun discoverServices(serviceType: String): Flow<MdnsService> {
            started += serviceType
            return services
        }

        override fun stopDiscovery() {}
    }

    private class Saved : MdnsHistoryDao {
        val rows = mutableListOf<MdnsHistoryEntry>()
        override fun getRecent(limit: Int): Flow<List<MdnsHistoryEntry>> = flowOf(rows)
        override fun search(query: String, limit: Int): Flow<List<MdnsHistoryEntry>> = flowOf(rows)
        override suspend fun getById(id: Long): MdnsHistoryEntry? = null
        override suspend fun insert(entry: MdnsHistoryEntry) { rows += entry }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    private val scanner = CountingScanner()
    private val history = Saved()
    private val access = FakeLocalNetworkAccess()
    private val service = MdnsService(serviceName = "nas", serviceType = "_smb._tcp.")

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = MdnsViewModel(scanner, history, access)

    @Test
    fun `while blocked no discovery starts, nothing is saved and the block is shown`() {
        access.denied = true
        val viewModel = viewModel()

        viewModel.startScan()

        assertEquals(emptyList<String>(), scanner.started)
        assertTrue(history.rows.isEmpty())
        assertTrue(viewModel.uiState.value.localNetworkBlocked)
        assertFalse(viewModel.uiState.value.isScanning)
    }

    @Test
    fun `access returning clears the notice and allows a scan`() {
        access.denied = true
        val viewModel = viewModel()
        viewModel.startScan()

        viewModel.refreshLocalNetworkAccess()
        assertTrue(viewModel.uiState.value.localNetworkBlocked)

        access.denied = false
        viewModel.refreshLocalNetworkAccess()
        assertFalse(viewModel.uiState.value.localNetworkBlocked)

        viewModel.startScan()
        assertTrue(viewModel.uiState.value.isScanning)
        assertEquals(8, scanner.started.size)
    }

    @Test
    fun `a new start after access returns drops the notice without a refresh`() {
        access.denied = true
        val viewModel = viewModel()
        viewModel.startScan()

        access.denied = false
        viewModel.startScan()

        assertFalse(viewModel.uiState.value.localNetworkBlocked)
    }

    @Test
    fun `a scan that lost access is not saved`() {
        val viewModel = viewModel()
        viewModel.startScan()
        scanner.services.tryEmit(service)

        access.denied = true
        viewModel.stopScan()

        assertTrue(history.rows.isEmpty())
        assertTrue(viewModel.uiState.value.localNetworkBlocked)
    }

    @Test
    fun `while allowed a stopped scan is saved and no block is shown`() {
        val viewModel = viewModel()
        viewModel.startScan()
        scanner.services.tryEmit(service)

        viewModel.stopScan()

        assertEquals(1, history.rows.single().serviceCount)
        assertFalse(viewModel.uiState.value.localNetworkBlocked)
    }
}
