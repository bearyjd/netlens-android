package com.ventouxlabs.netlens.feature.mdns

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.data.dao.MdnsHistoryDao
import com.ventouxlabs.netlens.core.data.model.MdnsHistoryEntry
import com.ventouxlabs.netlens.feature.mdns.engine.FakeMdnsScanner
import com.ventouxlabs.netlens.feature.mdns.model.MdnsService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MdnsHostileTextTest {

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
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

    @Test
    fun `advertised text is flattened and look-alike names stay separate rows`() = runTest {
        val scanner = FakeMdnsScanner()
        val history = Saved()
        val viewModel = MdnsViewModel(scanner, history, FakeLocalNetworkAccess())
        viewModel.startScan()

        scanner.emit(
            MdnsService(
                serviceName = "nas\u202E\nRouter",
                serviceType = "_http._tcp.",
                attributes = mapOf("pa\u202Eth" to "/a\nb", "path" to "/c"),
            ),
        )
        scanner.emit(MdnsService(serviceName = "nas Router", serviceType = "_http._tcp."))

        val services = viewModel.uiState.value.services
        assertEquals(listOf("nas Router", "nas Router"), services.map { it.serviceName })
        assertEquals(2, services.map { it.id }.distinct().size)
        assertEquals(mapOf("path" to "/a b", "path'" to "/c"), services.first().attributes)

        viewModel.stopScan()

        assertFalse(history.rows.single().servicesJson.contains('\u202E'))
    }
}
