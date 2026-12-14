package com.ventouxlabs.netlens.feature.dns

import androidx.annotation.StringRes
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult

/** A string resource with its arguments, so the screen and the export word a result the same way. */
internal data class DnsText(@StringRes val id: Int, val args: List<Any> = emptyList())

internal fun DnsTypeResult.summary(): DnsText = when (this) {
    is DnsTypeResult.TransportError -> if (timedOut) {
        DnsText(R.string.dns_summary_no_response, listOf(server, elapsedMs))
    } else {
        DnsText(R.string.dns_summary_query_failed, listOf(elapsedMs))
    }
    is DnsTypeResult.Response -> when {
        // The queried name does exist if it answered with an alias; the end of the chain does not.
        rcode == "NXDOMAIN" && answers.any { it.typeLabel == "CNAME" } ->
            DnsText(R.string.dns_summary_alias_nxdomain, listOf(elapsedMs))
        rcode == "NXDOMAIN" -> DnsText(R.string.dns_summary_nxdomain, listOf(elapsedMs))
        rcode != "NOERROR" -> DnsText(R.string.dns_summary_rcode, listOf(rcode, elapsedMs))
        requestedValues.isEmpty() ->
            DnsText(R.string.dns_summary_no_data, listOf(type.displayName, elapsedMs))
        else -> DnsText(R.string.dns_summary_ok, listOf(elapsedMs))
    }
}
