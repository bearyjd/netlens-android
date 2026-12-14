package com.ventouxlabs.netlens.feature.history

import com.ventouxlabs.netlens.core.data.model.DnsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.HistoryDetailData
import com.ventouxlabs.netlens.core.data.model.IpInfoHistoryEntry
import com.ventouxlabs.netlens.core.data.model.MdnsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.WhoisHistoryEntry
import com.ventouxlabs.netlens.core.data.repository.CombinedHistoryResults
import com.ventouxlabs.netlens.feature.history.model.HistoryDetailState
import com.ventouxlabs.netlens.feature.history.model.HistoryItem
import com.ventouxlabs.netlens.feature.history.model.ToolFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryHostileTextTest {

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun open(data: HistoryDetailData): HistoryDetailData {
        val repo = FakeHistoryRepository()
        repo.entry = data
        val viewModel = HistoryViewModel(repo)
        viewModel.selectEntry(HistoryItem(1, "Tool", "label", "summary", 0, ToolFilter.All, "route"))
        return (viewModel.detailState.value as HistoryDetailState.Loaded).data
    }

    @Test
    fun `list rows built from saved network text are flattened`() = runTest {
        val repo = FakeHistoryRepository()
        repo.recent.value = CombinedHistoryResults(
            tlsInspections = listOf(
                TlsHistoryEntry(1, 1, "example.com", 443, "CA\u202E\nx", "subject", "2027", "TLSv1.3", true),
            ),
        )

        val viewModel = HistoryViewModel(repo)

        assertEquals("Valid \u00B7 CA x", viewModel.state.value.items.single().secondarySummary)
    }

    @Test
    fun `a saved certificate is flattened when opened`() = runTest {
        val opened = open(
            HistoryDetailData.Tls(
                TlsHistoryEntry(1, 1, "example.com", 443, "I\u202Ea", "S\nb", "20\u200B27", "TLS\u00071", true),
            ),
        ) as HistoryDetailData.Tls

        assertEquals("Ia", opened.entry.issuer)
        assertEquals("S b", opened.entry.subject)
        assertEquals("2027", opened.entry.expiresAt)
        assertEquals("TLS 1", opened.entry.protocol)
    }

    @Test
    fun `a saved WHOIS record keeps its lines and loses its controls`() = runTest {
        val opened = open(
            HistoryDetailData.Whois(WhoisHistoryEntry(1, 1, "example.com", "a\u202Eb\r\nc\u001Bd")),
        ) as HistoryDetailData.Whois

        assertEquals("ab\nc d", opened.entry.rawResponse)
    }

    @Test
    fun `saved IP info is flattened when opened`() = runTest {
        val opened = open(
            HistoryDetailData.IpInfo(
                IpInfoHistoryEntry(1, 1, "203.0.113.1", "I\u202Esp", "O\nrg", "U\u200BS", "Ci\u2066ty", false),
            ),
        ) as HistoryDetailData.IpInfo

        assertEquals(listOf("Isp", "O rg", "US", "City"), opened.entry.run { listOf(isp, org, countryCode, city) })
    }

    @Test
    fun `strings inside saved DNS and mDNS lists are flattened`() = runTest {
        val dns = open(
            HistoryDetailData.Dns(
                DnsHistoryEntry(1, 1, "example.com", "TXT", """["TXT: a\u202Eb\nc"]"""),
            ),
        ) as HistoryDetailData.Dns
        val mdns = open(
            HistoryDetailData.Mdns(
                MdnsHistoryEntry(1, 1, 1, "[{\"name\":\"n\u202Eas\",\"port\":\"80\"}]"),
            ),
        ) as HistoryDetailData.Mdns

        assertEquals("""["TXT: ab c"]""", dns.entry.resultsJson)
        assertEquals("""[{"name":"nas","port":"80"}]""", mdns.entry.servicesJson)
    }
}
