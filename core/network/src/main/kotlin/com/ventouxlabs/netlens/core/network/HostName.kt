package com.ventouxlabs.netlens.core.network

/**
 * Validation for host strings that did not come from the user.
 *
 * A host is frequently *not* ours: a hostile device on the LAN picks its own mDNS/NetBIOS name, a
 * DNS lookup result can be routed into another tool, and a traceroute hop is whatever the network
 * said it was. Any of those can end up in a URI authority or a navigation route, where `/ ? # @`
 * escape their position — `192.168.1.1@evil.example` reads as a LAN device and loads
 * `evil.example`.
 *
 * Validating beats escaping here: no legitimate host needs those characters, so anything carrying
 * them is rejected outright rather than rendered inert and shown anyway.
 */
object HostName {

    // Only hexadecimal digits, dots and colons can reach here after sanitize.
    private fun isIpv6Literal(host: String): Boolean = try {
        java.net.URI("http://[$host]/")
        true
    } catch (_: java.net.URISyntaxException) {
        false
    }

    /** One pasted host only. Never turn hidden separators into a different destination. */
    fun fromClipboard(raw: String?): String? {
        if (raw == null || raw.length > 512) return null
        val text = raw.trim()
        if (DisplayText.flatten(text) != text || '%' in text) return null
        val host = sanitize(text) ?: return null
        if (':' in host && !isIpv6Literal(host)) return null
        if (':' !in host && text.startsWith("[")) return null
        return host
    }

    /**
     * The bare host — surrounding brackets and any IPv6 scope id stripped — or null if it is
     * neither a plain DNS name nor an IP literal.
     */
    fun sanitize(host: String): String? {
        val trimmed = host.trim().removeSurrounding("[", "]")
        // A link-local address carries a scope id ("fe80::1%wlan0"). '%' starts a percent-escape
        // in an authority, and the scope is meaningless to whichever app handles the intent — so
        // it is dropped, but only for an IPv6 literal. Stripping it from a DNS name would rewrite
        // "nas%00.local" into a different host ("nas") and hand it over as if it were what was
        // asked for; a name carrying '%' is refused instead.
        //
        // The colon test is load-bearing, not decoration. IPV6_LITERAL is deliberately loose and
        // has no colon of its own, so it matches any run of hex letters and dots — "dead",
        // "cafe", "1234". Without this, "cafe%evil.example" passed as a scoped literal and was
        // handed back as "cafe", which is the exact rewrite the paragraph above forbids. It only
        // looked fixed because the case that was tested ("nas") happens not to spell hex.
        val beforeScope = trimmed.substringBefore('%')
        val isScopedIpv6 = beforeScope != trimmed &&
            beforeScope.contains(':') &&
            IPV6_LITERAL.matches(beforeScope)
        val bare = if (isScopedIpv6) beforeScope else trimmed
        return when {
            bare.isEmpty() -> null
            bare.contains(':') -> if (IPV6_LITERAL.matches(bare)) bare else null
            DNS_NAME.matches(bare) -> bare
            else -> null
        }
    }

    /**
     * What the user typed, without the space some keyboards insert after punctuation (issue #250):
     * the ends are trimmed, and whitespace beside a '.' or ':' is removed. Other whitespace stays,
     * so that two words are refused by the tool rather than joined into a different host.
     *
     * This repairs typing and validates nothing; the result still goes through each tool's checks.
     */
    fun removeTypingSpaces(input: String): String = input.trim().replace(SPACED_PUNCTUATION, "$1")

    /** Automatic runs must not silently repair or redirect a supplied target. */
    fun canRun(host: String): Boolean {
        if (host.length !in 1..254 || sanitize(host) != host) return false
        if (':' in host) return try {
            java.net.URI("http://[$host]/")
            true
        } catch (_: java.net.URISyntaxException) {
            false
        }
        if (host.all { it.isDigit() || it == '.' }) {
            val parts = host.split('.')
            return parts.size == 4 && parts.all { part ->
                val octet = part.toIntOrNull()
                octet != null && octet in 0..255 && octet.toString() == part
            }
        }
        return true
    }

    private val SPACED_PUNCTUATION = Regex("[\\s\\p{Z}]*([.:])[\\s\\p{Z}]*")

    /**
     * [sanitize] plus IPv6 bracketing, ready to drop into a URI authority.
     */
    fun toAuthority(host: String): String? {
        val bare = sanitize(host) ?: return null
        return if (bare.contains(':')) "[$bare]" else bare
    }

    /**
     * Letters, digits and inner hyphens or underscores per label — which also covers IPv4 dotted
     * quads. Underscores are not legal in a public DNS hostname, but they are everywhere on a LAN
     * (`my_nas`), and mDNS service labels use them by design; rejecting them hid working hosts.
     * They carry no meaning in a URI authority, so admitting them costs nothing.
     */
    private val DNS_NAME =
        Regex("^[A-Za-z0-9_]([A-Za-z0-9_-]{0,61}[A-Za-z0-9_])?(\\.[A-Za-z0-9_]([A-Za-z0-9_-]{0,61}[A-Za-z0-9_])?)*\\.?$")

    /** Deliberately loose — Uri handles the exact shape; this only bars URI metacharacters. */
    private val IPV6_LITERAL = Regex("^[0-9A-Fa-f:.]+$")
}
