package com.ventouxlabs.netlens.feature.whois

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
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import com.ventouxlabs.netlens.core.data.dao.WhoisHistoryDao
import com.ventouxlabs.netlens.core.data.model.WhoisHistoryEntry
import com.ventouxlabs.netlens.feature.whois.engine.FakeDomainResolver
import com.ventouxlabs.netlens.feature.whois.engine.FakeRdnsResolver
import com.ventouxlabs.netlens.feature.whois.engine.FakeWhoisClient
import com.ventouxlabs.netlens.feature.whois.model.RdnsResult
import com.ventouxlabs.netlens.feature.whois.model.WhoisResult
import com.ventouxlabs.netlens.feature.whois.model.WhoisUiState

@OptIn(ExperimentalCoroutinesApi::class)
class WhoisViewModelTest {

    private lateinit var fakeWhoisClient: FakeWhoisClient
    private lateinit var fakeRdnsResolver: FakeRdnsResolver
    private lateinit var fakeDomainResolver: FakeDomainResolver
    private lateinit var viewModel: WhoisViewModel

    private val fakeWhoisHistoryDao = object : WhoisHistoryDao {
        override fun getRecent(limit: Int): Flow<List<WhoisHistoryEntry>> = flowOf(emptyList())
        override fun search(searchQuery: String, limit: Int): Flow<List<WhoisHistoryEntry>> = flowOf(emptyList())
        override suspend fun getById(id: Long): WhoisHistoryEntry? = null
        override suspend fun insert(entry: WhoisHistoryEntry) {}
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        fakeWhoisClient = FakeWhoisClient()
        fakeRdnsResolver = FakeRdnsResolver()
        fakeDomainResolver = FakeDomainResolver()
        viewModel = WhoisViewModel(fakeWhoisClient, fakeRdnsResolver, fakeDomainResolver, fakeWhoisHistoryDao)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state is Idle`() = runTest {
        viewModel.state.test {
            assertEquals(WhoisUiState.Idle, awaitItem())
        }
    }

    @Test
    fun `onQueryChanged updates query`() = runTest {
        viewModel.query.test {
            assertEquals("", awaitItem()) // initial

            viewModel.onQueryChanged("example.com")
            assertEquals("example.com", awaitItem())

            viewModel.onQueryChanged("google.com")
            assertEquals("google.com", awaitItem())
        }
    }

    @Test
    fun `lookup with blank input shows error`() = runTest {
        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("   ")

            val state = awaitItem()
            assertTrue(state is WhoisUiState.Error)
            assertEquals(
                "Please enter a domain or IP address",
                (state as WhoisUiState.Error).message,
            )
        }
    }

    @Test
    fun `lookup domain success transitions to Success`() = runTest {
        val whoisResult = WhoisResult(
            domain = "example.com",
            registrar = "Test Registrar",
            createdDate = "2020-01-01",
            expiryDate = "2025-01-01",
            nameServers = listOf("ns1.example.com", "ns2.example.com"),
            rawResponse = "Domain: example.com\nRegistrar: Test Registrar",
        )
        fakeWhoisClient.result = whoisResult
        fakeDomainResolver.ip = "93.184.216.34"
        fakeRdnsResolver.result = RdnsResult(
            ip = "93.184.216.34",
            hostnames = listOf("example.com"),
        )

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("example.com")

            val finalState = awaitStateWhere { it is WhoisUiState.Success }
            assertTrue(finalState is WhoisUiState.Success)
            val success = finalState as WhoisUiState.Success
            assertNotNull(success.whois)
            assertEquals("example.com", success.whois!!.domain)
            assertEquals("Test Registrar", success.whois.registrar)
            assertNotNull(success.rdns)
            assertEquals("93.184.216.34", success.rdns!!.ip)
        }
    }

    @Test
    fun `lookup domain with dns failure still succeeds with whois only`() = runTest {
        val whoisResult = WhoisResult(
            domain = "example.com",
            registrar = "Test Registrar",
            createdDate = "2020-01-01",
            expiryDate = "2025-01-01",
            nameServers = listOf("ns1.example.com"),
            rawResponse = "Domain: example.com",
        )
        fakeWhoisClient.result = whoisResult
        fakeDomainResolver.ip = null

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("example.com")

            val finalState = awaitStateWhere { it is WhoisUiState.Success }
            assertTrue(finalState is WhoisUiState.Success)
            val success = finalState as WhoisUiState.Success
            assertNotNull(success.whois)
            assertNull(success.rdns)
        }
    }

    @Test
    fun `lookup domain failure transitions to Error`() = runTest {
        fakeWhoisClient.error = RuntimeException("Connection refused")
        fakeDomainResolver.ip = null

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("example.com")

            val finalState = awaitStateWhere { it is WhoisUiState.Error }
            assertTrue(finalState is WhoisUiState.Error)
            assertEquals("Connection refused", (finalState as WhoisUiState.Error).message)
        }
    }

    @Test
    fun `lookup IP address performs rdns only`() = runTest {
        val rdnsResult = RdnsResult(
            ip = "8.8.8.8",
            hostnames = listOf("dns.google"),
        )
        fakeRdnsResolver.result = rdnsResult

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("8.8.8.8")

            val finalState = awaitStateWhere { it is WhoisUiState.Success }
            assertTrue(finalState is WhoisUiState.Success)
            val success = finalState as WhoisUiState.Success
            assertNull(success.whois)
            assertNotNull(success.rdns)
            assertEquals("8.8.8.8", success.rdns!!.ip)
            assertEquals(listOf("dns.google"), success.rdns.hostnames)
        }
    }

    @Test
    fun `IPv6 literal uses reverse DNS only`() = runTest {
        fakeRdnsResolver.result = RdnsResult(ip = "::1", hostnames = listOf("localhost"))
        viewModel.state.test {
            awaitItem()
            viewModel.lookup("::1")
            val result = awaitStateWhere { it is WhoisUiState.Success } as WhoisUiState.Success
            assertNull(result.whois)
            assertEquals("::1", result.rdns?.ip)
        }
    }

    @Test
    fun `lookup IP address with rdns failure transitions to Error`() = runTest {
        fakeRdnsResolver.error = RuntimeException("Reverse DNS failed")

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("8.8.8.8")

            val finalState = awaitStateWhere { it is WhoisUiState.Error }
            assertTrue(finalState is WhoisUiState.Error)
            assertEquals(
                "Reverse DNS failed",
                (finalState as WhoisUiState.Error).message,
            )
        }
    }

    @Test
    fun `lookup uses query value when no argument provided`() = runTest {
        val rdnsResult = RdnsResult(
            ip = "1.1.1.1",
            hostnames = listOf("one.one.one.one"),
        )
        fakeRdnsResolver.result = rdnsResult

        viewModel.onQueryChanged("1.1.1.1")

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup() // uses _query.value

            val finalState = awaitStateWhere { it is WhoisUiState.Success }
            assertTrue(finalState is WhoisUiState.Success)
            val success = finalState as WhoisUiState.Success
            assertNotNull(success.rdns)
            assertEquals("1.1.1.1", success.rdns!!.ip)
        }
    }

    @Test
    fun `buildExportText formats domain whois and rdns`() = runTest {
        val whoisResult = WhoisResult(
            domain = "example.com",
            registrar = "Test Registrar",
            createdDate = "2020-01-01",
            expiryDate = "2025-01-01",
            nameServers = listOf("ns1.example.com", "ns2.example.com"),
            rawResponse = "Domain: example.com\nRegistrar: Test Registrar",
        )
        fakeWhoisClient.result = whoisResult
        fakeDomainResolver.ip = "93.184.216.34"
        fakeRdnsResolver.result = RdnsResult(
            ip = "93.184.216.34",
            hostnames = listOf("example.com"),
        )
        viewModel.onQueryChanged("example.com")
        viewModel.lookup()

        val text = viewModel.buildExportText()
        assertTrue(text.contains("WHOIS for example.com:"))
        assertTrue(text.contains("Registrar: Test Registrar"))
        assertTrue(text.contains("Created: 2020-01-01"))
        assertTrue(text.contains("Expires: 2025-01-01"))
        assertTrue(text.contains("Name Servers: ns1.example.com, ns2.example.com"))
        assertTrue(text.contains("--- Raw ---"))
        assertTrue(text.contains("Reverse DNS for 93.184.216.34:"))
        assertTrue(text.contains("  example.com"))
    }

    @Test
    fun `buildExportText with null whois and present rdns`() = runTest {
        fakeRdnsResolver.result = RdnsResult(
            ip = "8.8.8.8",
            hostnames = listOf("dns.google"),
        )
        viewModel.onQueryChanged("8.8.8.8")
        viewModel.lookup("8.8.8.8")

        val text = viewModel.buildExportText()
        assertTrue(text.contains("WHOIS for 8.8.8.8:"))
        assertTrue(text.contains("Reverse DNS for 8.8.8.8:"))
        assertTrue(text.contains("  dns.google"))
        assertFalse(text.contains("Registrar"))
        assertFalse(text.contains("--- Raw ---"))
    }

    @Test
    fun `lookup trims whitespace from input`() = runTest {
        val rdnsResult = RdnsResult(
            ip = "8.8.4.4",
            hostnames = listOf("dns.google"),
        )
        fakeRdnsResolver.result = rdnsResult

        viewModel.state.test {
            awaitItem() // Idle

            viewModel.lookup("  8.8.4.4  ")

            val finalState = awaitStateWhere { it is WhoisUiState.Success }
            assertTrue(finalState is WhoisUiState.Success)
        }
    }
}

/** Awaits the first emitted WHOIS state satisfying [predicate]. */
private suspend fun TurbineTestContext<WhoisUiState>.awaitStateWhere(
    predicate: (WhoisUiState) -> Boolean,
): WhoisUiState {
    var item = awaitItem()
    while (!predicate(item)) item = awaitItem()
    return item
}
