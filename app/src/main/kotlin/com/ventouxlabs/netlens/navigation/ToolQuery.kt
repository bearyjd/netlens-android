package com.ventouxlabs.netlens.navigation

import com.ventouxlabs.netlens.core.network.HostName

/**
 * Vets the `query` argument one tool hands to another before it becomes a navigation route.
 *
 * The strings crossing this seam are hostnames and IPs the *network* supplied — an mDNS or
 * NetBIOS name a LAN device chose for itself, a DNS answer, a traceroute hop. They land in the
 * destination's input field and, from there, in URIs the destination builds. `ServiceLauncher`
 * already refuses to launch such a host; this closes the sibling path that merely prefills it.
 *
 * Route-shaped queries are left alone: LAN Scan takes a CIDR and Devices takes a free-text
 * search, neither of which is a host. A query that fails vetting yields an empty one, so the tap
 * still opens the tool — with a blank field rather than a hostile string in it.
 */
object ToolQuery {

    /** Unknown routes and routes taking no query fail closed to an empty query. */
    fun sanitize(route: String, query: String): String =
        when (ToolDestination.fromRoute(route)?.queryKind) {
            QueryKind.Host -> if (query.length <= 512) HostName.sanitize(query).orEmpty() else ""
            QueryKind.Url -> sanitizeUrl(query)
            QueryKind.Mac -> sanitizeMac(query)
            QueryKind.Cidr, QueryKind.Search -> query
            QueryKind.None, null -> ""
        }

    private const val OCTET = "(?:25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])"
    private val IPV4 = Regex("$OCTET(?:\\.$OCTET){3}")

    /** A dotted IPv4 address as saved, or null for anything else. */
    fun sanitizeIpv4(address: String?): String? = address?.takeIf { IPV4.matches(it) }

    /** Six hex octets with one separator (`:` or `-`), as `AA:BB:CC:DD:EE:FF`. */
    private val MAC = Regex("[0-9A-Fa-f]{2}([:-])[0-9A-Fa-f]{2}(?:\\1[0-9A-Fa-f]{2}){4}")

    /**
     * Only an address one network card can hold. The low bit of the first octet marks a group
     * address, which covers multicast and broadcast; all-zero means "no address".
     */
    private fun sanitizeMac(mac: String): String {
        if (!MAC.matches(mac)) return ""
        val octets = mac.split(':', '-').map { it.toInt(16) }
        if (octets.first() and 1 != 0 || octets.all { it == 0 }) return ""
        return mac.replace('-', ':').uppercase()
    }

    /**
     * Accepts `scheme://host[:port][/rest]` only when the host survives [HostName.sanitize].
     *
     * Parsed by hand rather than with `Uri`, so the rule stays a plain unit test — there is no
     * Robolectric in this repo, and an Android type here would make it untestable.
     */
    private fun sanitizeUrl(url: String): String {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd <= 0) return ""
        // Hidden characters can reorder or break what the field shows, wherever in the URL they sit.
        if (url.any { it.isHidden() }) return ""
        val scheme = url.substring(0, schemeEnd)
        if (scheme != "http" && scheme != "https") return ""

        val afterScheme = url.substring(schemeEnd + 3)
        // The authority ends at the first '/', '?' or '#' (RFC 3986 §3.2). Stopping only at '/'
        // folded a query or fragment into the host, so "http://nas?x=1" failed validation and
        // opened the tool blank — a silent no-op of the same shape as the prefill bug this branch
        // exists to fix.
        val authority = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' }
        val rest = afterScheme.removePrefix(authority)
        // Anything before an '@' is userinfo, which is exactly the trick this guards against:
        // "192.168.1.1@evil.example" would otherwise read as a LAN device and load evil.example.
        if (authority.contains('@')) return ""

        // An IPv6 authority is bracketed, so split the port off the last ':' outside the brackets.
        val hostPart = if (authority.startsWith("[")) {
            authority.substringBefore(']').removePrefix("[")
        } else {
            authority.substringBefore(':')
        }
        val port = authority.removePrefix(if (authority.startsWith("[")) "[$hostPart]" else hostPart)
        if (port.isNotEmpty() && !isValidPort(port)) return ""

        val safeAuthority = HostName.toAuthority(hostPart) ?: return ""
        return "$scheme://$safeAuthority$port$rest"
    }

    private fun Char.isHidden(): Boolean =
        isISOControl() || category == CharCategory.FORMAT ||
            category == CharCategory.LINE_SEPARATOR || category == CharCategory.PARAGRAPH_SEPARATOR

    /**
     * `:` followed by 1-5 digits inside the TCP range.
     *
     * A bare `:` used to pass — `drop(1).any { … }` is vacuously false on an empty string — and so
     * did `:99999999`, which then threw inside the HTTP client rather than being refused here.
     */
    private fun isValidPort(port: String): Boolean {
        if (!port.startsWith(":")) return false
        val digits = port.drop(1)
        if (digits.isEmpty() || digits.length > 5 || digits.any { !it.isDigit() }) return false
        return digits.toInt() in 1..65535
    }
}
