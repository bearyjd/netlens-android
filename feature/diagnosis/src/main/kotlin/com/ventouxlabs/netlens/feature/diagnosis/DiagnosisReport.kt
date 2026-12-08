package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls
import com.ventouxlabs.netlens.core.network.EvidenceTransport

internal data class DiagnosisLine(val label: String?, val value: String)
internal data class DiagnosisSection(val title: String, val lines: List<DiagnosisLine>)

internal fun networkSection(evidence: DefaultNetworkEvidence, text: (Int) -> String): DiagnosisSection {
    val lines = when (evidence) {
        DefaultNetworkEvidence.NoDefaultNetwork -> listOf(DiagnosisLine(null, text(R.string.diagnosis_no_default)))
        DefaultNetworkEvidence.NetworkChanged -> listOf(DiagnosisLine(null, text(R.string.diagnosis_changed)))
        DefaultNetworkEvidence.Unavailable -> listOf(DiagnosisLine(null, text(R.string.diagnosis_unavailable)))
        is DefaultNetworkEvidence.Reported -> listOf(
            DiagnosisLine(
                text(R.string.diagnosis_transport),
                evidence.transports.sorted().joinToString { text(it.label()) }
                    .ifEmpty { text(R.string.diagnosis_transport_unknown) },
            ),
            DiagnosisLine(
                text(R.string.diagnosis_vpn),
                text(if (evidence.usesVpn) R.string.diagnosis_vpn_yes else R.string.diagnosis_vpn_no),
            ),
            DiagnosisLine(
                text(R.string.diagnosis_validation),
                text(if (evidence.internetValidated) R.string.diagnosis_validated else R.string.diagnosis_unvalidated),
            ),
            DiagnosisLine(
                text(R.string.diagnosis_portal),
                text(if (evidence.captivePortalDetected) R.string.diagnosis_portal_yes else R.string.diagnosis_portal_unknown),
            ),
            DiagnosisLine(null, text(R.string.diagnosis_limits)),
        )
    }
    return DiagnosisSection(text(R.string.diagnosis_result), lines)
}

internal fun endpointSection(result: DefaultNetworkProbeResult, text: (Int) -> String): DiagnosisSection {
    val lines = when (result) {
        DefaultNetworkProbeResult.NoDefaultNetwork -> listOf(DiagnosisLine(null, text(R.string.diagnosis_no_default)))
        DefaultNetworkProbeResult.NetworkChanged -> listOf(DiagnosisLine(null, text(R.string.diagnosis_changed)))
        DefaultNetworkProbeResult.Unavailable -> listOf(DiagnosisLine(null, text(R.string.diagnosis_endpoint_unavailable)))
        is DefaultNetworkProbeResult.Checked -> {
            val dns = when (result.dns) {
                EndpointDns.RESOLVED -> R.string.diagnosis_dns_resolved
                EndpointDns.UNRESOLVED -> R.string.diagnosis_dns_unresolved
                EndpointDns.TIMED_OUT -> R.string.diagnosis_dns_timeout
            }
            val tls = when (result.tls) {
                EndpointTls.CONNECTED -> R.string.diagnosis_tls_connected
                EndpointTls.FAILED -> R.string.diagnosis_tls_failed
                EndpointTls.SKIPPED_DNS -> R.string.diagnosis_tls_skipped_dns
                EndpointTls.SKIPPED_ADDRESS -> R.string.diagnosis_tls_skipped_address
                EndpointTls.SKIPPED_PROXY -> R.string.diagnosis_tls_skipped_proxy
            }
            listOf(
                DiagnosisLine(text(R.string.diagnosis_dns_label), text(dns)),
                DiagnosisLine(text(R.string.diagnosis_tls_label), text(tls)),
                DiagnosisLine(null, text(R.string.diagnosis_endpoint_limits)),
            )
        }
    }
    val target = DiagnosisLine(text(R.string.diagnosis_endpoint_host), "${DefaultNetworkProbe.HOST}:${DefaultNetworkProbe.PORT}")
    return DiagnosisSection(text(R.string.diagnosis_endpoint_title), listOf(target) + lines)
}

internal fun diagnosisReport(
    evidence: DefaultNetworkEvidence?,
    endpoint: DefaultNetworkProbeResult?,
    text: (Int) -> String,
): String? {
    val sections = listOfNotNull(evidence?.let { networkSection(it, text) }, endpoint?.let { endpointSection(it, text) })
    if (sections.isEmpty()) return null
    return buildString {
        appendLine(text(R.string.diagnosis_report_title))
        if (sections.size > 1) appendLine(text(R.string.diagnosis_report_timing))
        for (section in sections) {
            appendLine()
            appendLine(section.title)
            for (line in section.lines) {
                if (line.label != null) append(line.label).append(": ")
                appendLine(line.value)
            }
        }
    }.trimEnd()
}

private fun EvidenceTransport.label(): Int = when (this) {
    EvidenceTransport.WIFI -> R.string.diagnosis_wifi
    EvidenceTransport.CELLULAR -> R.string.diagnosis_cellular
    EvidenceTransport.ETHERNET -> R.string.diagnosis_ethernet
    EvidenceTransport.BLUETOOTH -> R.string.diagnosis_bluetooth
}
