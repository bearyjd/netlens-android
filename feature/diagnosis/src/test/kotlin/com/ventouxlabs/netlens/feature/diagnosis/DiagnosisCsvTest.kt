package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls
import com.ventouxlabs.netlens.core.network.EvidenceTransport
import com.ventouxlabs.netlens.core.network.export.csvCell
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DiagnosisCsvTest {
    private val network = DefaultNetworkEvidence.Reported(
        transports = setOf(EvidenceTransport.WIFI),
        usesVpn = false,
        internetValidated = true,
        captivePortalDetected = false,
    )
    private val endpoint = DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.FAILED)

    @Test
    fun `there is no CSV before any check finishes`() {
        assertNull(diagnosisCsv(null, null, ::text))
    }

    @Test
    fun `each reported check has one row with its outcome`() {
        val lines = requireNotNull(diagnosisCsv(network, endpoint, ::text)).split("\r\n")

        assertEquals("\"section\",\"check\",\"outcome\",\"detail\",\"destination\",\"note\"", lines.first())
        assertEquals(
            listOf(
                "transport" to "reported",
                "vpn" to "reported",
                "internet_validation" to "passed",
                "sign_in_portal" to "inconclusive",
                "dns_lookup" to "passed",
                "tls_connection" to "failed",
            ),
            outcomes(network, endpoint),
        )
        val note = "${text(R.string.diagnosis_endpoint_limits)} ${text(R.string.diagnosis_report_timing)}"
        assertEquals(
            "\"endpoint\",\"tls_connection\",\"failed\",\"${text(R.string.diagnosis_tls_failed)}\"," +
                "\"www.google.com:443\",\"$note\"",
            lines.last(),
        )
    }

    @Test
    fun `a passive-only CSV neither names the destination nor mentions timing`() {
        val csv = requireNotNull(diagnosisCsv(network, null, ::text))
        assertEquals(5, csv.split("\r\n").size)
        assertFalse(csv.contains("www.google.com"))
        assertFalse(csv.contains(text(R.string.diagnosis_report_timing)))
    }

    @Test
    fun `checks that could not be read are listed as inconclusive`() {
        listOf(
            DefaultNetworkEvidence.NoDefaultNetwork,
            DefaultNetworkEvidence.NetworkChanged,
            DefaultNetworkEvidence.Unavailable,
        ).forEach { evidence ->
            assertEquals(List(4) { "inconclusive" }, outcomes(evidence, null).map { it.second })
        }
        listOf(
            DefaultNetworkProbeResult.NetworkChanged,
            DefaultNetworkProbeResult.Unavailable,
        ).forEach { result ->
            assertEquals(List(2) { "inconclusive" }, outcomes(null, result).map { it.second })
        }
    }

    @Test
    fun `an endpoint check without a default network was not attempted`() {
        val rows = outcomes(null, DefaultNetworkProbeResult.NoDefaultNetwork)
        assertEquals(listOf("dns_lookup" to "not_attempted", "tls_connection" to "not_attempted"), rows)
    }

    @Test
    fun `limits are noted only beside a result`() {
        assertEquals(List(4) { text(R.string.diagnosis_limits) }, notes(network, null))
        assertEquals(List(2) { text(R.string.diagnosis_endpoint_limits) }, notes(null, endpoint))

        listOf(
            DefaultNetworkEvidence.NoDefaultNetwork,
            DefaultNetworkEvidence.NetworkChanged,
            DefaultNetworkEvidence.Unavailable,
        ).forEach { evidence -> assertEquals(List(4) { "" }, notes(evidence, null)) }
        listOf(
            DefaultNetworkProbeResult.NoDefaultNetwork,
            DefaultNetworkProbeResult.NetworkChanged,
            DefaultNetworkProbeResult.Unavailable,
        ).forEach { result -> assertEquals(List(2) { "" }, notes(null, result)) }
    }

    @Test
    fun `rows without a result still say the checks may differ in time`() {
        val timing = text(R.string.diagnosis_report_timing)
        val limits = "${text(R.string.diagnosis_limits)} $timing"

        assertEquals(
            List(4) { limits } + List(2) { timing },
            notes(network, DefaultNetworkProbeResult.NoDefaultNetwork),
        )
    }

    @Test
    fun `timeouts are inconclusive and skipped connections are not attempted`() {
        val timedOut = DefaultNetworkProbeResult.Checked(EndpointDns.TIMED_OUT, EndpointTls.SKIPPED_DNS)
        assertEquals(listOf("inconclusive", "not_attempted"), outcomes(null, timedOut).map { it.second })

        val unresolved = DefaultNetworkProbeResult.Checked(EndpointDns.UNRESOLVED, EndpointTls.SKIPPED_DNS)
        assertEquals(listOf("failed", "not_attempted"), outcomes(null, unresolved).map { it.second })

        listOf(EndpointTls.SKIPPED_ADDRESS, EndpointTls.SKIPPED_PROXY).forEach { tls ->
            val skipped = DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, tls)
            assertEquals("not_attempted", outcomes(null, skipped).last().second)
        }
    }

    @Test
    fun `cells that start like a formula are neutralized`() {
        listOf("=1+1", "+1", "-1", "@SUM(A1)", "\uFF1D1", "\uFF0B1", "\uFF0D1", "\uFF20A").forEach {
            assertEquals("\"'$it\"", csvCell(it))
        }
        // Leading whitespace, line breaks and invisible characters must not shield the operator.
        listOf("\t=1", "\r\n=1", "  =1", "\u200B=1", "\u202E=1", "\u00A0=1").forEach {
            assertEquals("\"'=1\"", csvCell(it))
        }
    }

    @Test
    fun `quotes and line breaks cannot start another cell or row`() {
        assertEquals("\"a\"\",\"\"=1\"", csvCell("a\",\"=1"))
        assertEquals("\"a =1\"", csvCell("a\r\n=1"))
        assertEquals("\"\"", csvCell(""))
    }

    @Test
    fun `translated wording is neutralized in every column that carries it`() {
        val csv = requireNotNull(diagnosisCsv(network, endpoint) { "=cmd" })
        assertTrue(csv.contains("\"'=cmd\""))
        assertFalse(csv.contains("\"=cmd"))
    }

    private fun outcomes(
        evidence: DefaultNetworkEvidence?,
        result: DefaultNetworkProbeResult?,
    ): List<Pair<String, String>> = cells(evidence, result).map { it[1] to it[2] }

    private fun notes(evidence: DefaultNetworkEvidence?, result: DefaultNetworkProbeResult?): List<String> =
        cells(evidence, result).map { it.last() }

    private fun cells(evidence: DefaultNetworkEvidence?, result: DefaultNetworkProbeResult?): List<List<String>> =
        requireNotNull(diagnosisCsv(evidence, result, ::text))
            .split("\r\n")
            .drop(1)
            .map { row -> row.removeSurrounding("\"").split("\",\"") }

    private fun text(id: Int): String = "resource($id)"
}
