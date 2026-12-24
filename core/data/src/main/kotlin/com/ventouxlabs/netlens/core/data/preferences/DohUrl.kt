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
fun isDohUrl(value: String): Boolean {
    if (value.length > MAX_URL_LENGTH) return false
    val uri = try {
        URI(value)
    } catch (_: URISyntaxException) {
        return false
    }
    return uri.scheme.equals("https", ignoreCase = true) &&
        !uri.host.isNullOrEmpty() &&
        uri.rawUserInfo == null &&
        uri.rawFragment == null &&
        (uri.port == -1 || uri.port in 1..MAX_PORT)
}
