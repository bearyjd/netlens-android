package com.ventouxlabs.netlens.feature.diagnosis

import androidx.annotation.StringRes
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls

/** Most urgent first: the headline is the first finding in this order. */
internal enum class Severity { PROBLEM, UNKNOWN, NOTE, OK }

/** A tool the user can open with a host already filled in. [query] is empty for a tool that takes none. */
internal data class NextStep(@StringRes val label: Int, val route: String, val query: String)

internal data class Finding(
    val severity: Severity,
    @StringRes val headline: Int,
    @StringRes val detail: Int,
    val steps: List<NextStep> = emptyList(),
)

internal data class Verdict(val primary: Finding, val others: List<Finding>)

private const val TEST_HOST = DefaultNetworkProbe.HOST

private val pingTestHost = NextStep(R.string.diagnosis_step_ping, "ping", TEST_HOST)
private val traceTestHost = NextStep(R.string.diagnosis_step_traceroute, "traceroute", TEST_HOST)
private val dnsTestHost = NextStep(R.string.diagnosis_step_dns, "dns", TEST_HOST)
private val tlsTestHost = NextStep(R.string.diagnosis_step_tls, "tls", TEST_HOST)
private val vpnStatus = NextStep(R.string.diagnosis_step_vpn, "vpnstatus", "")

/**
 * Turns what Android reported, and the optional endpoint check, into one headline plus the rest.
 *
 * Two sources and nothing else: [evidence] is Android's own view of the default network (no traffic
 * is sent for it) and [endpoint] is the result of the explicit check against [TEST_HOST]. A finding
 * never claims more than its source can show, so the passive snapshot never says anything about DNS
 * speed or reachability. Next steps only ever name [TEST_HOST], which the privacy text already
 * discloses; the report's rule of leaving out Wi-Fi names and IP addresses stays intact.
 *
 * Returns null while there is nothing to judge.
 */
internal fun diagnose(evidence: DefaultNetworkEvidence?, endpoint: DefaultNetworkProbeResult?): Verdict? {
    // Endpoint findings come first: on equal severity the test of a real host is more specific than
    // Android's general signal, so it leads (for example a DNS failure over "not confirmed").
    val findings = buildList {
        endpoint?.let { addAll(endpointFindings(it)) }
        evidence?.let { addAll(passiveFindings(it)) }
    }.distinctBy { it.headline }
    if (findings.isEmpty()) return null
    val ordered = findings.sortedBy { it.severity } // stable: equal severities keep the order above
    return Verdict(primary = ordered.first(), others = ordered.drop(1))
}

private fun passiveFindings(evidence: DefaultNetworkEvidence): List<Finding> = when (evidence) {
    DefaultNetworkEvidence.NoDefaultNetwork -> listOf(noNetwork)
    DefaultNetworkEvidence.NetworkChanged -> listOf(networkChanged)
    DefaultNetworkEvidence.Unavailable -> listOf(detailsUnavailable)
    is DefaultNetworkEvidence.Reported -> buildList {
        when {
            evidence.captivePortalDetected -> add(
                Finding(Severity.PROBLEM, R.string.diagnosis_v_portal, R.string.diagnosis_v_portal_detail),
            )
            !evidence.internetValidated -> add(
                Finding(
                    Severity.PROBLEM,
                    R.string.diagnosis_v_unvalidated,
                    R.string.diagnosis_v_unvalidated_detail,
                    listOf(pingTestHost),
                ),
            )
            else -> add(Finding(Severity.OK, R.string.diagnosis_v_validated, R.string.diagnosis_v_validated_detail))
        }
        if (evidence.usesVpn) {
            add(Finding(Severity.NOTE, R.string.diagnosis_v_vpn, R.string.diagnosis_v_vpn_detail, listOf(vpnStatus)))
        }
    }
}

private fun endpointFindings(result: DefaultNetworkProbeResult): List<Finding> = when (result) {
    DefaultNetworkProbeResult.NoDefaultNetwork -> listOf(noNetwork)
    DefaultNetworkProbeResult.NetworkChanged -> listOf(networkChanged)
    DefaultNetworkProbeResult.Unavailable -> listOf(
        Finding(Severity.UNKNOWN, R.string.diagnosis_v_endpoint_unavailable, R.string.diagnosis_v_endpoint_unavailable_detail),
    )
    is DefaultNetworkProbeResult.Checked -> listOf(checkedFinding(result.dns, result.tls))
}

private fun checkedFinding(dns: EndpointDns, tls: EndpointTls): Finding = when {
    dns == EndpointDns.UNRESOLVED ->
        Finding(Severity.PROBLEM, R.string.diagnosis_v_dns_failed, R.string.diagnosis_v_dns_failed_detail, listOf(dnsTestHost))
    dns == EndpointDns.TIMED_OUT ->
        Finding(Severity.PROBLEM, R.string.diagnosis_v_dns_timeout, R.string.diagnosis_v_dns_timeout_detail, listOf(dnsTestHost))
    tls == EndpointTls.SKIPPED_ADDRESS ->
        Finding(Severity.PROBLEM, R.string.diagnosis_v_local_address, R.string.diagnosis_v_local_address_detail, listOf(dnsTestHost))
    tls == EndpointTls.SKIPPED_PROXY ->
        Finding(Severity.NOTE, R.string.diagnosis_v_proxy, R.string.diagnosis_v_proxy_detail)
    tls == EndpointTls.FAILED -> Finding(
        Severity.PROBLEM,
        R.string.diagnosis_v_tls_failed,
        R.string.diagnosis_v_tls_failed_detail,
        listOf(pingTestHost, traceTestHost, tlsTestHost),
    )
    tls == EndpointTls.CONNECTED ->
        Finding(Severity.OK, R.string.diagnosis_v_endpoint_ok, R.string.diagnosis_v_endpoint_ok_detail)
    // SKIPPED_DNS with a resolved lookup is not produced by the probe; do not guess a verdict for it.
    else -> Finding(Severity.UNKNOWN, R.string.diagnosis_v_endpoint_unavailable, R.string.diagnosis_v_endpoint_unavailable_detail)
}

private val noNetwork = Finding(Severity.PROBLEM, R.string.diagnosis_v_no_network, R.string.diagnosis_v_no_network_detail)
private val networkChanged = Finding(Severity.UNKNOWN, R.string.diagnosis_v_changed, R.string.diagnosis_v_changed_detail)
private val detailsUnavailable = Finding(Severity.UNKNOWN, R.string.diagnosis_v_unavailable, R.string.diagnosis_v_unavailable_detail)
