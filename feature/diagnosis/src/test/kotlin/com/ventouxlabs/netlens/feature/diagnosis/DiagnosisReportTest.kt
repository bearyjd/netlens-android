package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls
import com.ventouxlabs.netlens.core.network.EvidenceTransport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DiagnosisReportTest {
    private val network = DefaultNetworkEvidence.Reported(
        transports = setOf(EvidenceTransport.WIFI),
        usesVpn = true,
        internetValidated = false,
        captivePortalDetected = true,
    )
    private val endpoint = DefaultNetworkProbeResult.Checked(EndpointDns.RESOLVED, EndpointTls.FAILED)

    @Test
    fun `report is unavailable before any checks finish`() {
        assertNull(diagnosisReport(null, null, ::text))
    }

    @Test
    fun `combined report includes only the allowlisted evidence and fixed destination`() {
        assertEquals(
            listOf(
                text(R.string.diagnosis_report_title),
                text(R.string.diagnosis_report_timing),
                "",
                text(R.string.diagnosis_result),
                "${text(R.string.diagnosis_transport)}: ${text(R.string.diagnosis_wifi)}",
                "${text(R.string.diagnosis_vpn)}: ${text(R.string.diagnosis_vpn_yes)}",
                "${text(R.string.diagnosis_validation)}: ${text(R.string.diagnosis_unvalidated)}",
                "${text(R.string.diagnosis_portal)}: ${text(R.string.diagnosis_portal_yes)}",
                text(R.string.diagnosis_limits),
                "",
                text(R.string.diagnosis_endpoint_title),
                "${text(R.string.diagnosis_endpoint_host)}: www.google.com:443",
                "${text(R.string.diagnosis_dns_label)}: ${text(R.string.diagnosis_dns_resolved)}",
                "${text(R.string.diagnosis_tls_label)}: ${text(R.string.diagnosis_tls_failed)}",
                text(R.string.diagnosis_endpoint_limits),
            ).joinToString("\n"),
            diagnosisReport(network, endpoint, ::text),
        )
    }

    @Test
    fun `a passive-only report does not imply that the external host was contacted`() {
        val report = requireNotNull(diagnosisReport(network, null, ::text))
        assertFalse(report.contains("www.google.com"))
        assertFalse(report.contains(text(R.string.diagnosis_report_timing)))
    }

    @Test
    fun `a changed network reports uncertainty without invented DNS or TLS outcomes`() {
        val report = requireNotNull(diagnosisReport(null, DefaultNetworkProbeResult.NetworkChanged, ::text))
        assertTrue(report.contains(text(R.string.diagnosis_changed)))
        assertFalse(report.contains(text(R.string.diagnosis_dns_label)))
        assertFalse(report.contains(text(R.string.diagnosis_tls_label)))
    }

    private fun text(id: Int): String = "resource($id)"
}
