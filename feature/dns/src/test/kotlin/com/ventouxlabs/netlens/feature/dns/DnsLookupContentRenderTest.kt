package com.ventouxlabs.netlens.feature.dns

import app.cash.paparazzi.Paparazzi
import com.ventouxlabs.netlens.feature.dns.model.DnsError
import com.ventouxlabs.netlens.feature.dns.model.DnsLookupUiState
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsRecord
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import org.junit.Rule
import org.junit.Test

/**
 * Composition smoke tests — see `AndroidScreenshotConventionPlugin`.
 *
 * The multi-type case matters here beyond coverage: each type adds its own header, summary and
 * record items to one lazy list, keyed by a namespace and the type. Rendering several at once is
 * what exercises those keys.
 */
class DnsLookupContentRenderTest {

    @get:Rule
    val paparazzi = Paparazzi()

    private fun render(state: DnsLookupUiState) = paparazzi.snapshot {
        DnsLookupContent(
            state = state,
            onDomainChanged = {},
            onTypeToggled = {},
            onDetailsToggled = {},
            onLookup = {},
            onNavigateToTool = { _, _ -> },
        )
    }

    @Test
    fun `the idle empty state renders`() {
        render(DnsLookupUiState())
    }

    private fun response(type: DnsRecordType, vararg values: String) = DnsTypeResult.Response(
        type = type,
        server = "8.8.8.8",
        elapsedMs = 12,
        rcode = "NOERROR",
        answers = values.map { DnsRecord(type.displayName, "example.com.", it, 300) },
    )

    @Test
    fun `several record types render together`() {
        render(
            DnsLookupUiState(
                domain = "example.com",
                selectedTypes = setOf(DnsRecordType.A, DnsRecordType.AAAA, DnsRecordType.MX),
                results = listOf(
                    response(DnsRecordType.A, "93.184.216.34", "93.184.216.35"),
                    response(DnsRecordType.AAAA, "2606:2800:220:1:248:1893:25c8:1946")
                        .copy(flags = listOf("tc", "rd"), omittedAnswers = 4),
                    response(DnsRecordType.MX, "10 mail.example.com."),
                ),
            ),
        )
    }

    @Test
    fun `negative and failed results render`() {
        render(
            DnsLookupUiState(
                domain = "example.invalid",
                results = listOf(
                    response(DnsRecordType.A).copy(rcode = "NXDOMAIN"),
                    response(DnsRecordType.MX),
                    response(DnsRecordType.TXT).copy(rcode = "SERVFAIL"),
                    DnsTypeResult.TransportError(DnsRecordType.AAAA, "8.8.8.8", 10_000, "Timed out", timedOut = true),
                    DnsTypeResult.TransportError(DnsRecordType.NS, "8.8.8.8", 4, "Refused", timedOut = false),
                ),
            ),
        )
    }

    @Test
    fun `expanded details render`() {
        val result = response(DnsRecordType.A).copy(
            flags = listOf("rd", "ra"),
            authority = listOf(DnsRecord("SOA", "example.com.", "ns. admin. 1 2 3 4 5", 900)),
            omittedAuthority = 2,
        )
        paparazzi.snapshot { DnsSummaryCard(result = result, expanded = true, onToggle = {}) }
    }

    @Test
    fun `a lookup in progress renders`() {
        render(DnsLookupUiState(domain = "example.com", isLoading = true))
    }

    @Test
    fun `each error kind renders`() {
        render(DnsLookupUiState(error = DnsError.EmptyDomain))
        render(DnsLookupUiState(domain = "example.com", selectedTypes = emptySet(), error = DnsError.NoTypes))
        render(DnsLookupUiState(domain = "example.com", error = DnsError.LookupFailed("SERVFAIL")))
    }
}
