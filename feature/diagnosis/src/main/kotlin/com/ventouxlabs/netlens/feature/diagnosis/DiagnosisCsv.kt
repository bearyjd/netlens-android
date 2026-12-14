package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.EndpointDns
import com.ventouxlabs.netlens.core.network.EndpointTls

/**
 * The CSV form of the report: one row per reported check. It is built from the same allowlisted
 * evidence as the text report, so it carries no SSID, BSSID or IP address.
 *
 * Column names, check names and outcomes are fixed tokens so that two reports can be compared
 * whatever language they were made in; `detail` and `note` hold the on-screen wording. As in the
 * text report, the limits of a check are stated only beside a result it actually produced.
 */
internal fun diagnosisCsv(
    evidence: DefaultNetworkEvidence?,
    endpoint: DefaultNetworkProbeResult?,
    text: (Int) -> String,
): String? {
    if (evidence == null && endpoint == null) return null
    val timing = text(R.string.diagnosis_report_timing).takeIf { evidence != null && endpoint != null }
    fun note(limits: Int?) = listOfNotNull(limits?.let(text), timing).joinToString(" ")

    val rows = mutableListOf(listOf("section", "check", "outcome", "detail", "destination", "note"))
    evidence?.let { current ->
        val note = note(R.string.diagnosis_limits.takeIf { current is DefaultNetworkEvidence.Reported })
        networkChecks(current, text).forEach {
            rows.add(listOf("network", it.check, it.outcome.token, it.detail, "", note))
        }
    }
    endpoint?.let { result ->
        val destination = "${DefaultNetworkProbe.HOST}:${DefaultNetworkProbe.PORT}"
        val note = note(R.string.diagnosis_endpoint_limits.takeIf { result is DefaultNetworkProbeResult.Checked })
        endpointChecks(result, text).forEach {
            rows.add(listOf("endpoint", it.check, it.outcome.token, it.detail, destination, note))
        }
    }
    return rows.joinToString("\r\n") { row -> row.joinToString(",", transform = ::csvCell) }
}

/**
 * Quotes a cell (RFC 4180) and stops a spreadsheet from evaluating it: a value that starts like a
 * formula gets a leading apostrophe. Flattening first removes the tabs, line breaks and invisible
 * characters that could otherwise hide that first character.
 */
internal fun csvCell(value: String): String {
    val flat = DisplayText.flatten(value).orEmpty()
    val safe = if (flat.firstOrNull() in FORMULA_PREFIXES) "'$flat" else flat
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

// The last four are the full-width forms, which some spreadsheets also read as operators.
private val FORMULA_PREFIXES = setOf('=', '+', '-', '@', '\uFF1D', '\uFF0B', '\uFF0D', '\uFF20')

private enum class Outcome(val token: String) {
    PASSED("passed"),
    FAILED("failed"),
    REPORTED("reported"),
    INCONCLUSIVE("inconclusive"),
    NOT_ATTEMPTED("not_attempted"),
}

private data class Check(val check: String, val outcome: Outcome, val detail: String)

private fun networkChecks(evidence: DefaultNetworkEvidence, text: (Int) -> String): List<Check> {
    fun inconclusive(reason: Int) = listOf("transport", "vpn", "internet_validation", "sign_in_portal")
        .map { Check(it, Outcome.INCONCLUSIVE, text(reason)) }

    return when (evidence) {
        DefaultNetworkEvidence.NoDefaultNetwork -> inconclusive(R.string.diagnosis_no_default)
        DefaultNetworkEvidence.NetworkChanged -> inconclusive(R.string.diagnosis_changed)
        DefaultNetworkEvidence.Unavailable -> inconclusive(R.string.diagnosis_unavailable)
        is DefaultNetworkEvidence.Reported -> listOf(
            Check(
                "transport",
                if (evidence.transports.isEmpty()) Outcome.INCONCLUSIVE else Outcome.REPORTED,
                evidence.transports.sorted().joinToString { text(it.label()) }
                    .ifEmpty { text(R.string.diagnosis_transport_unknown) },
            ),
            Check(
                "vpn",
                Outcome.REPORTED,
                text(if (evidence.usesVpn) R.string.diagnosis_vpn_yes else R.string.diagnosis_vpn_no),
            ),
            Check(
                "internet_validation",
                if (evidence.internetValidated) Outcome.PASSED else Outcome.INCONCLUSIVE,
                text(if (evidence.internetValidated) R.string.diagnosis_validated else R.string.diagnosis_unvalidated),
            ),
            Check(
                "sign_in_portal",
                if (evidence.captivePortalDetected) Outcome.REPORTED else Outcome.INCONCLUSIVE,
                text(if (evidence.captivePortalDetected) R.string.diagnosis_portal_yes else R.string.diagnosis_portal_unknown),
            ),
        )
    }
}

private fun endpointChecks(result: DefaultNetworkProbeResult, text: (Int) -> String): List<Check> {
    fun unfinished(outcome: Outcome, reason: Int) = listOf("dns_lookup", "tls_connection")
        .map { Check(it, outcome, text(reason)) }

    return when (result) {
        // The probe returns this before it sends anything.
        DefaultNetworkProbeResult.NoDefaultNetwork ->
            unfinished(Outcome.NOT_ATTEMPTED, R.string.diagnosis_no_default)
        DefaultNetworkProbeResult.NetworkChanged -> unfinished(Outcome.INCONCLUSIVE, R.string.diagnosis_changed)
        DefaultNetworkProbeResult.Unavailable ->
            unfinished(Outcome.INCONCLUSIVE, R.string.diagnosis_endpoint_unavailable)
        is DefaultNetworkProbeResult.Checked -> listOf(
            Check(
                "dns_lookup",
                when (result.dns) {
                    EndpointDns.RESOLVED -> Outcome.PASSED
                    EndpointDns.UNRESOLVED -> Outcome.FAILED
                    EndpointDns.TIMED_OUT -> Outcome.INCONCLUSIVE
                },
                text(result.dns.message()),
            ),
            Check(
                "tls_connection",
                when (result.tls) {
                    EndpointTls.CONNECTED -> Outcome.PASSED
                    EndpointTls.FAILED -> Outcome.FAILED
                    EndpointTls.SKIPPED_DNS, EndpointTls.SKIPPED_ADDRESS, EndpointTls.SKIPPED_PROXY ->
                        Outcome.NOT_ATTEMPTED
                },
                text(result.tls.message()),
            ),
        )
    }
}
