package com.ventouxlabs.netlens.feature.dns

import androidx.annotation.StringRes
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult

/** A string resource with its arguments, so the screen and the export word a result the same way. */
internal data class DnsText(@StringRes val id: Int, val args: List<Any> = emptyList())

internal fun DnsTypeResult.summary(): DnsText = when (this) {
    is DnsTypeResult.TransportError ->
        DnsText(R.string.dns_summary_no_response, listOf(server, elapsedMs))
    is DnsTypeResult.Response -> when {
        rcode == "NXDOMAIN" -> DnsText(R.string.dns_summary_nxdomain, listOf(elapsedMs))
        rcode != "NOERROR" -> DnsText(R.string.dns_summary_rcode, listOf(rcode, elapsedMs))
        // With records left out, one of the requested type may be among them.
        requestedRecords.isEmpty() && omittedAnswers == 0 ->
            DnsText(R.string.dns_summary_no_data, listOf(type.displayName, elapsedMs))
        else -> DnsText(R.string.dns_summary_ok, listOf(elapsedMs))
    }
}
