package com.ventouxlabs.netlens.feature.whois

import com.ventouxlabs.netlens.core.data.dao.WhoisHistoryDao
import com.ventouxlabs.netlens.core.data.model.WhoisHistoryEntry
import com.ventouxlabs.netlens.feature.whois.engine.FakeDomainResolver
import com.ventouxlabs.netlens.feature.whois.engine.FakeRdnsResolver
import com.ventouxlabs.netlens.feature.whois.engine.FakeWhoisClient
import com.ventouxlabs.netlens.feature.whois.model.RdnsResult
import com.ventouxlabs.netlens.feature.whois.model.WhoisResult
import com.ventouxlabs.netlens.feature.whois.model.WhoisUiState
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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WhoisHostileTextTest {

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Saved : WhoisHistoryDao {
        val rows = mutableListOf<WhoisHistoryEntry>()
        override fun getRecent(limit: Int): Flow<List<WhoisHistoryEntry>> = flowOf(rows)
        override fun search(searchQuery: String, limit: Int): Flow<List<WhoisHistoryEntry>> = flowOf(rows)
        override suspend fun getById(id: Long): WhoisHistoryEntry? = null
        override suspend fun insert(entry: WhoisHistoryEntry) { rows += entry }
        override suspend fun deleteById(id: Long) {}
        override suspend fun deleteOlderThan(before: Long) {}
        override suspend fun deleteAll() {}
    }

    @Test
    fun `record fields and reverse names are flattened and the raw record keeps its lines`() = runTest {
        val client = FakeWhoisClient()
        client.result = WhoisResult(
            domain = "example.com",
            registrar = "Good\u202E Registrar",
            createdDate = "2020\u000B01",
            expiryDate = "2030\u200B",
            nameServers = listOf("ns1\u2066.example", "\u200B"),
            rawResponse = "Registrar: a\u202Eb\r\n   Status:\tok\u001B[2J\nend",
        )
        val rdns = FakeRdnsResolver()
        rdns.result = RdnsResult("93.184.216.34", listOf("host\u202E.example\nRegistrar: forged"))
        val domains = FakeDomainResolver()
        domains.ip = "93.184.216.34"
        val history = Saved()
        val viewModel = WhoisViewModel(client, rdns, domains, history)

        viewModel.lookup("example.com")

        val state = viewModel.state.value as WhoisUiState.Success
        val whois = requireNotNull(state.whois)
        assertEquals("Good Registrar", whois.registrar)
        assertEquals("2020 01", whois.createdDate)
        assertEquals("2030", whois.expiryDate)
        assertEquals(listOf("ns1.example"), whois.nameServers)
        assertEquals("Registrar: ab\n   Status:\tok [2J\nend", whois.rawResponse)
        assertEquals(listOf("host.example Registrar: forged"), state.rdns?.hostnames)
        assertEquals(whois.rawResponse, history.rows.single().rawResponse)
    }

    @Test
    fun `a reverse lookup of an address flattens the name`() = runTest {
        val rdns = FakeRdnsResolver()
        rdns.result = RdnsResult("8.8.8.8", listOf("dns\u202E.google"))
        val viewModel = WhoisViewModel(FakeWhoisClient(), rdns, FakeDomainResolver(), Saved())

        viewModel.lookup("8.8.8.8")

        assertEquals(listOf("dns.google"), (viewModel.state.value as WhoisUiState.Success).rdns?.hostnames)
    }

    @Test
    fun `an error that quotes the referral line is flattened`() = runTest {
        val client = FakeWhoisClient()
        client.error = IllegalArgumentException("Invalid refer server hostname: a\u202Eb\u0007c")
        val viewModel = WhoisViewModel(client, FakeRdnsResolver(), FakeDomainResolver(), Saved())

        viewModel.lookup("example.com")

        assertEquals(WhoisUiState.Error("Invalid refer server hostname: ab c"), viewModel.state.value)
    }
}
