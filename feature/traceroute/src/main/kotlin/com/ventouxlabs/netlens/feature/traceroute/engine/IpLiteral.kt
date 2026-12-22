package com.ventouxlabs.netlens.feature.traceroute.engine

import java.net.Inet4Address
import java.net.InetAddress

// No leading zeros: a platform parser may not accept them, and would then look the text up as a name.
private val IPV4_LITERAL = Regex("""(?:(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(?:25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)""")
private val IPV6_GROUP = Regex("""[0-9a-fA-F]{1,4}""")

private fun isIpv6Literal(text: String): Boolean {
    if (':' !in text) return false
    val halves = text.split("::")
    if (halves.size > 2) return false
    val groups = halves.flatMap { if (it.isEmpty()) emptyList() else it.split(':') }
    // Only the last group may be a dotted IPv4 tail, which stands for two groups.
    val hasIpv4Tail = !text.endsWith(':') && groups.lastOrNull()?.contains('.') == true
    if (hasIpv4Tail && !IPV4_LITERAL.matches(groups.last())) return false
    val hexGroups = if (hasIpv4Tail) groups.dropLast(1) else groups
    if (!hexGroups.all(IPV6_GROUP::matches)) return false
    val count = hexGroups.size + if (hasIpv4Tail) 2 else 0
    return if (halves.size == 2) count <= 7 else count == 8
}

/**
 * The address [text] spells out, or null for anything else. Never does a DNS lookup: [resolve]
 * sees only text whose whole syntax is that of an address.
 */
internal fun parseIpLiteral(
    text: String,
    resolve: (String) -> InetAddress = InetAddress::getByName,
): InetAddress? {
    if (!IPV4_LITERAL.matches(text) && !isIpv6Literal(text)) return null
    return try {
        resolve(text)
    } catch (_: Exception) {
        null
    }
}

/**
 * Whether [text] is an address that may be pinged by itself. Loopback and unspecified addresses are
 * this phone, multicast and broadcast are many devices, and a link-local address only means
 * something with the interface it was heard on, which the trace does not keep.
 */
internal fun isPingable(text: String): Boolean {
    val address = parseIpLiteral(text) ?: return false
    return !address.isAnyLocalAddress && !address.isLoopbackAddress && !address.isMulticastAddress &&
        !address.isLinkLocalAddress && !isBroadcast(address)
}

/** Compares the bytes, so "::ffff:255.255.255.255", which parses to the IPv4 address, counts too. */
private fun isBroadcast(address: InetAddress): Boolean =
    address is Inet4Address && address.address.all { it == 0xFF.toByte() }
