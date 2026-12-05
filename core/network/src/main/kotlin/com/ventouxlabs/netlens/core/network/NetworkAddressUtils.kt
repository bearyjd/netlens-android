package com.ventouxlabs.netlens.core.network

fun calculateNetworkAddress(ip: String, prefixLength: Int): String {
    val parts = ip.split(".")
    if (parts.size != 4) return ip
    val ipInt = parts.fold(0L) { acc, part ->
        (acc shl 8) or (part.toIntOrNull()?.toLong() ?: return ip)
    }
    val mask = if (prefixLength == 0) 0L else (0xFFFFFFFFL shl (32 - prefixLength)) and 0xFFFFFFFFL
    val network = ipInt and mask
    return "${(network shr 24) and 0xFF}.${(network shr 16) and 0xFF}.${(network shr 8) and 0xFF}.${network and 0xFF}"
}

/**
 * The first, middle and last host addresses of the IPv4 network [ip] belongs to, without repeats.
 * Just [ip] if it does not parse, or for a /31 or /32, which have no separate network address.
 */
fun spreadHostAddresses(ip: String, prefixLength: Int): List<String> {
    val octets = ip.split(".").map { it.toIntOrNull() }
    val parses = octets.size == 4 && octets.all { it != null && it in 0..255 }
    if (!parses || prefixLength !in 0..30) return listOf(ip)
    val address = octets.filterNotNull().fold(0L) { acc, octet -> (acc shl 8) or octet.toLong() }
    val hostBits = 0xFFFFFFFFL shr prefixLength
    val first = (address and hostBits.inv()) + 1
    val last = (address or hostBits) - 1
    return listOf(first, first + (last - first) / 2, last).distinct().map { host ->
        "${(host shr 24) and 0xFF}.${(host shr 16) and 0xFF}.${(host shr 8) and 0xFF}.${host and 0xFF}"
    }
}
