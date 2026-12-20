package com.ventouxlabs.netlens.feature.dns

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.ventouxlabs.netlens.core.data.dao.DnsHistoryDao
import com.ventouxlabs.netlens.core.data.model.DnsHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.DnsQueryOptions
import com.ventouxlabs.netlens.feature.dns.engine.FakeDnsResolver
import com.ventouxlabs.netlens.feature.dns.model.DnsError
import com.ventouxlabs.netlens.feature.dns.model.DnsLookupUiState
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsRecord
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult

@OptIn(ExperimentalCoroutinesApi::class)
class DnsLookupViewModelTest {

    private lateinit var fakeDnsResolver: FakeDnsResolver
    private lateinit var viewModel: DnsLookupViewModel

    private val inserted = mutableListOf<DnsHistoryEntry>()

    private val fakeDnsHistoryDao = object : DnsHistoryDao {
        override fun getRecent(limit: Int): Flow<List<DnsHistoryEntry>> = flowOf(emptyList())
        override fun search(searchQuery: String, limit: Int): Flow<List<DnsHistoryEntry>> = flowOf(emptyList())
        override suspend fun getById(id: Long): DnsHistoryEntry? = null
        override suspend fun insert(entry: DnsHistoryEntry) {
            inserted.add(entry)
        }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    private fun record(type: String, value: String) = DnsRecord(type, "example.com.", value, 3600)

    private fun response(type: DnsRecordType, vararg answers: DnsRecord, rcode: String = "NOERROR") =
        DnsTypeResult.Response(type, "8.8.8.8", 12, rcode, answers = answers.toList())

    private fun fakeText(text: DnsText) = "string ${text.id} ${text.args}"

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeDnsResolver = FakeDnsResolver()
        viewModel = DnsLookupViewModel(fakeDnsResolver, fakeDnsHistoryDao, SavedStateHandle())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `completed results keep the executed domain and record types after edits`() = runTest {
        viewModel.onDomainChanged(" example.com ")
        viewModel.onTypeToggled(DnsRecordType.AAAA)
        viewModel.onTypeToggled(DnsRecordType.TXT)
        viewModel.lookup()
        testScheduler.runCurrent()

        viewModel.onDomainChanged("other.example")
        viewModel.onTypeToggled(DnsRecordType.MX)
        assertEquals(DnsQueryOptions("example.com", setOf("A", "TXT")), viewModel.state.value.resultQuery)
    }

    @Test
    fun `automatic lookup keeps the selected record types and refuses unknown options`() = runTest {
        assertFalse(viewModel.runQuery(DnsQueryOptions("example.com", setOf("A", "bogus"))))
        assertFalse(viewModel.runQuery(DnsQueryOptions("a@b", setOf("A"))))
        fakeDnsResolver.result = Result.success(listOf(response(DnsRecordType.A, record("A", "192.0.2.1"))))
        assertTrue(viewModel.runQuery(DnsQueryOptions("example.com", setOf("A"))))
        assertEquals(setOf(DnsRecordType.A), viewModel.state.value.selectedTypes)
    }

    @Test
    fun `opening prefills a query without running and survives deep link recreation`() = runTest {
        val savedState = SavedStateHandle()
        val linked = DnsLookupViewModel(fakeDnsResolver, fakeDnsHistoryDao, savedState)
        linked.applyInitialDomain("from-link.example")
        assertEquals("from-link.example", linked.state.value.domain)
        assertTrue(linked.openQuery(DnsQueryOptions("saved.example", setOf("TXT", "MX"))))

        linked.applyInitialDomain("from-link.example")
        val restored = DnsLookupViewModel(fakeDnsResolver, fakeDnsHistoryDao, savedState)
        restored.applyInitialDomain("from-link.example")
        assertEquals(
            DnsLookupUiState(domain = "saved.example", selectedTypes = setOf(DnsRecordType.TXT, DnsRecordType.MX)),
            restored.state.value,
        )
        assertNull(fakeDnsResolver.lastDomain)
        assertNull(restored.state.value.resultQuery)
        restored.lookup()
        testScheduler.runCurrent()
        assertEquals(DnsQueryOptions("saved.example", setOf("TXT", "MX")), restored.state.value.resultQuery)
        assertEquals(setOf(DnsRecordType.TXT, DnsRecordType.MX), fakeDnsResolver.lastTypes)
    }

    @Test
    fun `initial state has default values`() = runTest {
        viewModel.state.test {
            val state = awaitItem()
            assertEquals("", state.domain)
            assertEquals(setOf(DnsRecordType.A, DnsRecordType.AAAA), state.selectedTypes)
            assertEquals(emptyList<DnsTypeResult>(), state.results)
            assertFalse(state.isLoading)
            assertNull(state.error)
        }
    }

    @Test
    fun `onDomainChanged updates domain`() = runTest {
        viewModel.state.test {
            awaitItem() // initial state
            viewModel.onDomainChanged("example.com")
            assertEquals("example.com", awaitItem().domain)
        }
    }

    @Test
    fun `onTypeToggled adds type not in selection`() = runTest {
        viewModel.state.test {
            awaitItem() // initial state has A, AAAA
            viewModel.onTypeToggled(DnsRecordType.MX)
            val state = awaitItem()
            assertTrue(state.selectedTypes.contains(DnsRecordType.MX))
            assertTrue(state.selectedTypes.contains(DnsRecordType.A))
            assertTrue(state.selectedTypes.contains(DnsRecordType.AAAA))
        }
    }

    @Test
    fun `onTypeToggled removes type already in selection`() = runTest {
        viewModel.state.test {
            awaitItem() // initial state has A, AAAA
            viewModel.onTypeToggled(DnsRecordType.A)
            val state = awaitItem()
            assertFalse(state.selectedTypes.contains(DnsRecordType.A))
            assertTrue(state.selectedTypes.contains(DnsRecordType.AAAA))
        }
    }

    @Test
    fun `lookup with blank domain sets error`() = runTest {
        viewModel.state.test {
            awaitItem() // initial
            viewModel.lookup()
            assertEquals(DnsError.EmptyDomain, awaitItem().error)
        }
    }

    @Test
    fun `lookup with empty selected types sets error`() = runTest {
        viewModel.onDomainChanged("example.com")
        // Remove both default types
        viewModel.onTypeToggled(DnsRecordType.A)
        viewModel.onTypeToggled(DnsRecordType.AAAA)

        viewModel.state.test {
            awaitItem() // current state
            viewModel.lookup()
            assertEquals(DnsError.NoTypes, awaitItem().error)
        }
    }

    @Test
    fun `lookup with success shows results`() = runTest {
        val expectedResults = listOf(
            response(DnsRecordType.A, record("A", "93.184.216.34")),
        )
        fakeDnsResolver.result = Result.success(expectedResults)
        viewModel.onDomainChanged("example.com")

        viewModel.state.test {
            awaitItem() // current state
            viewModel.lookup()
            val loadingState = awaitItem()
            assertTrue(loadingState.isLoading)
            val finalState = awaitItem()
            assertFalse(finalState.isLoading)
            assertEquals(expectedResults, finalState.results)
            assertNull(finalState.error)
        }
    }

    @Test
    fun `lookup with failure shows error`() = runTest {
        fakeDnsResolver.result = Result.failure(RuntimeException("Network error"))
        viewModel.onDomainChanged("example.com")

        viewModel.state.test {
            awaitItem() // current state
            viewModel.lookup()
            awaitItem() // loading state
            val finalState = awaitItem()
            assertFalse(finalState.isLoading)
            assertEquals(DnsError.LookupFailed("Network error"), finalState.error)
            assertEquals(emptyList<DnsTypeResult>(), finalState.results)
        }
    }

    @Test
    fun `lookup with failure and null message shows default error`() = runTest {
        fakeDnsResolver.result = Result.failure(RuntimeException())
        viewModel.onDomainChanged("example.com")

        viewModel.state.test {
            awaitItem() // current state
            viewModel.lookup()
            awaitItem() // loading state
            val finalState = awaitItem()
            assertEquals(DnsError.LookupFailed(null), finalState.error)
        }
    }

    @Test
    fun `lookup clears previous error and results`() = runTest {
        fakeDnsResolver.result = Result.failure(RuntimeException("fail"))
        viewModel.onDomainChanged("example.com")
        viewModel.lookup() // first lookup fails

        val successResults = listOf(
            response(DnsRecordType.A, record("A", "93.184.216.34")),
        )
        fakeDnsResolver.result = Result.success(successResults)

        viewModel.state.test {
            awaitItem() // current error state
            viewModel.lookup()
            awaitItem() // loading state
            val finalState = awaitItem()
            assertNull(finalState.error)
            assertEquals(successResults, finalState.results)
        }
    }

    @Test
    fun `history keeps only answered records of the requested type`() = runTest {
        fakeDnsResolver.result = Result.success(
            listOf(
                response(DnsRecordType.A, record("CNAME", "edge.example.net."), record("A", "192.0.2.1")),
                response(DnsRecordType.MX, rcode = "SERVFAIL"),
                DnsTypeResult.TransportError(DnsRecordType.AAAA, "8.8.8.8", 10_000, "Timed out", timedOut = true),
            ),
        )
        viewModel.onDomainChanged("example.com")
        viewModel.onTypeToggled(DnsRecordType.MX)
        viewModel.lookup()
        testScheduler.runCurrent()

        assertEquals("A", inserted.single().recordType)
        assertEquals("""["A: 192.0.2.1"]""", inserted.single().resultsJson)
        assertEquals(3, viewModel.state.value.results.size)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun `history keeps records past the display cap`() = runTest {
        fakeDnsResolver.result = Result.success(
            listOf(
                response(DnsRecordType.A, record("A", "192.0.2.1"))
                    .copy(omittedAnswers = 1, requestedValues = listOf("192.0.2.1", "192.0.2.2")),
            ),
        )
        viewModel.onDomainChanged("example.com")
        viewModel.lookup()
        testScheduler.runCurrent()

        assertEquals("""["A: 192.0.2.1","A: 192.0.2.2"]""", inserted.single().resultsJson)
    }

    @Test
    fun `expanded details are not carried into another lookup`() = runTest {
        viewModel.onDomainChanged("example.com")
        viewModel.lookup()
        testScheduler.runCurrent()
        viewModel.onDetailsToggled(DnsRecordType.A)
        assertEquals(setOf(DnsRecordType.A), viewModel.state.value.expandedTypes)

        viewModel.lookup()
        testScheduler.runCurrent()
        assertTrue(viewModel.state.value.expandedTypes.isEmpty())

        viewModel.onDetailsToggled(DnsRecordType.A)
        assertTrue(viewModel.openQuery(DnsQueryOptions("saved.example", setOf("A"))))
        assertTrue(viewModel.state.value.expandedTypes.isEmpty())
    }

    @Test
    fun `a lookup nothing answered is shown but not saved`() = runTest {
        fakeDnsResolver.result = Result.success(
            listOf(
                response(DnsRecordType.A, rcode = "SERVFAIL"),
                DnsTypeResult.TransportError(DnsRecordType.AAAA, "8.8.8.8", 10_000, "Timed out", timedOut = true),
            ),
        )
        viewModel.onDomainChanged("example.com")
        viewModel.lookup()
        testScheduler.runCurrent()

        assertTrue(inserted.isEmpty())
        assertNull(viewModel.state.value.resultQuery)
        assertEquals(2, viewModel.state.value.results.size)
        val text = viewModel.buildExportText(::fakeText)
        assertTrue(text.contains("--- AAAA Records ---"))
        assertTrue(text.contains("Timed out"))
    }

    @Test
    fun `buildExportText labels other types and includes the authority section`() = runTest {
        fakeDnsResolver.result = Result.success(
            listOf(
                response(DnsRecordType.A, record("CNAME", "edge.example.net."))
                    .copy(authority = listOf(record("SOA", "ns.example.net.")), omittedAnswers = 3),
            ),
        )
        viewModel.onDomainChanged("example.com")
        viewModel.lookup()
        testScheduler.runCurrent()

        val text = viewModel.buildExportText(::fakeText)
        assertTrue(text.contains("example.com.  CNAME  edge.example.net.  TTL=3600"))
        assertTrue(text.contains("example.com.  SOA  ns.example.net.  TTL=3600"))
        assertTrue(text.contains(fakeText(DnsText(R.string.dns_records_omitted, listOf(3)))))
        assertTrue(text.contains(fakeText(DnsText(R.string.dns_detail_server, listOf("8.8.8.8")))))
    }

    @Test
    fun `buildExportText formats grouped results`() = runTest {
        val results = listOf(
            response(DnsRecordType.A, record("A", "93.184.216.34")),
            response(DnsRecordType.AAAA, record("AAAA", "2606:2800:220:1::248")),
        )
        fakeDnsResolver.result = Result.success(results)
        viewModel.onDomainChanged("example.com")
        viewModel.lookup()

        val text = viewModel.buildExportText(::fakeText)
        assertTrue(text.contains("DNS Lookup for example.com:"))
        assertTrue(text.contains("--- A Records ---"))
        assertTrue(text.contains("example.com.  93.184.216.34  TTL=3600"))
        assertTrue(text.contains("--- AAAA Records ---"))
        assertTrue(text.contains("example.com.  2606:2800:220:1::248  TTL=3600"))
    }

    @Test
    fun `buildExportText with no results shows domain only`() = runTest {
        fakeDnsResolver.result = Result.success(emptyList())
        viewModel.onDomainChanged("empty.example.com")
        viewModel.lookup()

        val text = viewModel.buildExportText(::fakeText)
        assertTrue(text.contains("DNS Lookup for empty.example.com:"))
        assertFalse(text.contains("---"))
    }

    @Test
    fun `lookup trims domain whitespace`() = runTest {
        val expectedResults = listOf(
            response(DnsRecordType.A, record("A", "93.184.216.34")),
        )
        fakeDnsResolver.result = Result.success(expectedResults)
        viewModel.onDomainChanged("  example.com  ")

        viewModel.state.test {
            awaitItem() // current state
            viewModel.lookup()
            awaitItem() // loading state
            val finalState = awaitItem()
            assertEquals(expectedResults, finalState.results)
            assertEquals("example.com", fakeDnsResolver.lastDomain)
        }
    }
}
