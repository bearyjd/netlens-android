package com.ventouxlabs.netlens.core.data.preferences

import java.net.URI
import java.net.URISyntaxException

private const val MAX_URL_LENGTH = 2_048
private const val MAX_PORT = 65_535

/**
 * True for an address a DNS-over-HTTPS query can be sent to: `https` only, with a host, and without
 * credentials or a fragment. A private address is allowed, as it is for a plain DNS server: the
 * user types this in Settings, and a home resolver is a normal choice. Never resolves the host.
 */
fun isDohUrl(value: String): Boolean = serverUri(value, "https") != null

/** True for a DNS-over-TLS server: `tls://host` with an optional port. The same rules as [isDohUrl], and no path or query. */
fun isDotUrl(value: String): Boolean = bareServerUri(value, "tls") != null

/**
 * True for a DNS-over-QUIC server: `quic://host` with an optional port. The same rules as [isDotUrl],
 * but the host must be a name: the QUIC library cannot check a certificate against an IP address.
 */
fun isDoqUrl(value: String): Boolean {
    val host = bareServerUri(value, "quic")?.host ?: return false
    return ':' !in host && host.any { it != '.' && !it.isDigit() }
}

private fun bareServerUri(value: String, scheme: String): URI? =
    serverUri(value, scheme)?.takeIf { it.rawPath.isNullOrEmpty() && it.rawQuery == null }

private fun serverUri(value: String, scheme: String): URI? {
    if (value.length > MAX_URL_LENGTH) return null
    val uri = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return null
    }
    return uri.takeIf {
        it.scheme.equals(scheme, ignoreCase = true) &&
            !it.host.isNullOrEmpty() &&
            it.rawUserInfo == null &&
            it.rawFragment == null &&
            (it.port == -1 || it.port in 1..MAX_PORT)
    }
}
