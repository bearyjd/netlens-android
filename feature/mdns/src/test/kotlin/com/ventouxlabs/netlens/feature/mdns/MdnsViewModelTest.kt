package com.ventouxlabs.netlens.feature.mdns

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import app.cash.turbine.test
import app.cash.turbine.TurbineTestContext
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
import com.ventouxlabs.netlens.core.data.dao.MdnsHistoryDao
import com.ventouxlabs.netlens.core.data.model.MdnsHistoryEntry
import com.ventouxlabs.netlens.feature.mdns.engine.FakeMdnsScanner
import com.ventouxlabs.netlens.feature.mdns.model.MdnsService
import com.ventouxlabs.netlens.feature.mdns.model.MdnsUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalCoroutinesApi::class)
class MdnsViewModelTest {

    private lateinit var fakeScanner: FakeMdnsScanner
    private lateinit var viewModel: MdnsViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeScanner = FakeMdnsScanner()
        viewModel = MdnsViewModel(fakeScanner, FakeMdnsHistoryDao(), FakeLocalNetworkAccess())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has defaults`() = runTest {
        viewModel.uiState.test {
            val state = awaitItem()
            assertEquals(MdnsUiState(), state)
            assertEquals(emptyList<MdnsService>(), state.services)
            assertFalse(state.isScanning)
            assertNull(state.error)
        }
    }

    @Test
    fun `startScan sets isScanning to true`() = runTest {
        viewModel.uiState.test {
            awaitItem() // initial state

            viewModel.startScan()

            val scanningState = awaitItem()
            assertTrue(scanningState.isScanning)
            assertEquals(emptyList<MdnsService>(), scanningState.services)
            assertNull(scanningState.error)
        }
    }

    @Test
    fun `services discovered are added to state`() = runTest {
        val service1 = MdnsService(
            serviceName = "My Printer",
            serviceType = "_http._tcp.",
            host = "192.168.1.100",
            port = 80,
        )
        val service2 = MdnsService(
            serviceName = "NAS Server",
            serviceType = "_smb._tcp.",
            host = "192.168.1.101",
            port = 445,
        )

        viewModel.uiState.test {
            awaitItem() // initial state

            viewModel.startScan()
            awaitItem() // isScanning = true

            fakeScanner.emit(service1)
            val stateWith1 = awaitItem()
            assertEquals(1, stateWith1.services.size)
            assertEquals(service1, stateWith1.services[0])

            fakeScanner.emit(service2)
            val stateWith2 = awaitItem()
            assertEquals(2, stateWith2.services.size)
            assertEquals(service2, stateWith2.services[1])
        }
    }

    @Test
    fun `duplicate services are not added`() = runTest {
        val service = MdnsService(
            serviceName = "My Printer",
            serviceType = "_http._tcp.",
            host = "192.168.1.100",
            port = 80,
        )

        viewModel.uiState.test {
            awaitItem() // initial state

            viewModel.startScan()
            awaitItem() // isScanning = true

            fakeScanner.emit(service)
            val stateWith1 = awaitItem()
            assertEquals(1, stateWith1.services.size)

            // Send the same service again -- should be deduped by name+type
            fakeScanner.emit(service)
            // No new emission expected since state didn't change (same object returned)
            expectNoEvents()
        }
    }

    @Test
    fun `stopScan stops scanning and sets isScanning to false`() = runTest {
        viewModel.uiState.test {
            awaitItem() // initial state

            viewModel.startScan()
            awaitItem() // isScanning = true

            viewModel.stopScan()

            val finalState = awaitItem()
            assertFalse(finalState.isScanning)
        }
    }

    @Test
    fun `scan with flow error shows error in state`() = runTest {
        // Create a scanner that emits an error inside the Flow (via catch operator)
        // rather than throwing synchronously from discoverServices().
        val errorScanner = object : com.ventouxlabs.netlens.feature.mdns.engine.MdnsScanner {
            override fun discoverServices(serviceType: String): kotlinx.coroutines.flow.Flow<MdnsService> {
                return kotlinx.coroutines.flow.flow {
                    throw RuntimeException("Network error")
                }
            }

            override fun stopDiscovery() {}
        }
        val errorViewModel = MdnsViewModel(errorScanner, FakeMdnsHistoryDao(), FakeLocalNetworkAccess())

        errorViewModel.uiState.test {
            awaitItem() // initial state

            errorViewModel.startScan()

            val finalState = awaitStateWhere { !it.isScanning }
            assertEquals("Network error", finalState.error)
        }
    }

    @Test
    fun `flow error resets isScanning so retry is allowed`() = runTest {
        val retryScanner = object : com.ventouxlabs.netlens.feature.mdns.engine.MdnsScanner {
            var shouldFail = true

            override fun discoverServices(serviceType: String): Flow<MdnsService> {
                return if (shouldFail) {
                    kotlinx.coroutines.flow.flow { throw RuntimeException("Network error") }
                } else {
                    flowOf(
                        MdnsService(
                            serviceName = "Recovered",
                            serviceType = "_http._tcp.",
                            host = "1.1.1.1",
                            port = 80,
                        ),
                    )
                }
            }

            override fun stopDiscovery() {}
        }
        val retryViewModel = MdnsViewModel(retryScanner, FakeMdnsHistoryDao(), FakeLocalNetworkAccess())

        retryViewModel.startScan()
        // The catch block must clear isScanning, otherwise the guard blocks any retry.
        assertFalse(retryViewModel.uiState.value.isScanning)
        assertEquals("Network error", retryViewModel.uiState.value.error)

        // Retry succeeds now that the guard no longer blocks a fresh scan.
        retryScanner.shouldFail = false
        retryViewModel.startScan()
        assertTrue(retryViewModel.uiState.value.services.isNotEmpty())
    }

    @Test
    fun `startScan while already scanning is ignored`() = runTest {
        viewModel.uiState.test {
            awaitItem() // initial state

            viewModel.startScan()
            awaitItem() // isScanning = true

            // Calling startScan again should be a no-op due to guard clause
            viewModel.startScan()
            expectNoEvents()
        }
    }

    @Test
    fun `export flattens control characters so a hostile name cannot forge entries`() = runTest {
        viewModel.uiState.test {
            awaitItem()
            viewModel.startScan()
            awaitItem()

            fakeScanner.emit(
                MdnsService(
                    serviceName = "nas\n_ssh._tcp. forged\r\n  Host: 10.0.0.1:22",
                    serviceType = "_http._tcp.\n",
                    host = "192.168.1.5\nevil",
                    port = 80,
                    attributes = mapOf("k\ney" to "v\u0000al\nue"),
                ),
            )
            awaitItem()
        }

        val lines = viewModel.buildExportText().lines()
        // header, count, service line, host line, one attribute line
        assertEquals(5, lines.size)
        assertEquals("nas _ssh._tcp. forged Host: 10.0.0.1:22 (_http._tcp.)", lines[2])
        assertEquals("  Host: 192.168.1.5 evil:80", lines[3])
        assertEquals("  k ey=v al ue", lines[4])
    }
}

/** Awaits the first emitted mDNS state satisfying [predicate]. */
private suspend fun TurbineTestContext<MdnsUiState>.awaitStateWhere(
    predicate: (MdnsUiState) -> Boolean,
): MdnsUiState {
    var item = awaitItem()
    while (!predicate(item)) item = awaitItem()
    return item
}

private class FakeMdnsHistoryDao : MdnsHistoryDao {
    override fun getRecent(limit: Int): Flow<List<MdnsHistoryEntry>> = flowOf(emptyList())
    override fun search(query: String, limit: Int): Flow<List<MdnsHistoryEntry>> = flowOf(emptyList())
    override suspend fun getById(id: Long): MdnsHistoryEntry? = null
    override suspend fun insert(entry: MdnsHistoryEntry) {}
    override suspend fun deleteById(id: Long) {}
    override suspend fun deleteOlderThan(before: Long) {}
    override suspend fun deleteAll() {}
}
