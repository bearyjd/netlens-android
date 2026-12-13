package com.ventouxlabs.netlens.core.iperf

/**
 * Decides whether a throughput test may start. A run is allowed only against a numeric private IPv4
 * address on a subnet the Wi-Fi link is directly connected to, and never while a VPN is the default
 * network, because the sockets are bound to the Wi-Fi network and a VPN would otherwise carry or
 * block them. Every rule fails closed; there is no override.
 */
object LanTargetPolicy {
    const val MAX_SECONDS = 30
    const val MIN_SECONDS = 1

    fun decide(request: ThroughputRequest, network: LanNetworkState): PolicyDecision {
        val address = parseIpv4(request.host) ?: return PolicyDecision.Refused(RefusalReason.INVALID_ADDRESS)
        if (!isRfc1918(address)) return PolicyDecision.Refused(RefusalReason.NOT_PRIVATE_ADDRESS)
        if (request.port !in 1..65535) return PolicyDecision.Refused(RefusalReason.INVALID_PORT)
        if (request.seconds !in MIN_SECONDS..MAX_SECONDS) return PolicyDecision.Refused(RefusalReason.INVALID_DURATION)
        if (network.wifiSubnets.isEmpty()) return PolicyDecision.Refused(RefusalReason.NO_WIFI_NETWORK)
        if (network.defaultNetworkIsVpn) return PolicyDecision.Refused(RefusalReason.VPN_ACTIVE)

        val subnet = network.wifiSubnets.firstOrNull { contains(it, address) }
            ?: return PolicyDecision.Refused(RefusalReason.NOT_ON_WIFI_SUBNET)
        val mask = maskOf(subnet.prefixLength)
        val hostBits = address.inv() and mask.inv()
        val isNetworkAddress = hostBits == 0
        val isBroadcast = hostBits == mask.inv()
        // A /31 or /32 has no separate network or broadcast address, but is not a LAN a phone scans.
        if (subnet.prefixLength > 30 || isNetworkAddress || isBroadcast || address == subnet.address) {
            return PolicyDecision.Refused(RefusalReason.NOT_A_HOST_ADDRESS)
        }
        return PolicyDecision.Allowed(address)
    }

    /** Strict dotted-quad: exactly four decimal octets, no leading zeros, no signs, no extra characters. */
    fun parseIpv4(text: String): Int? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        var value = 0
        for (part in parts) {
            if (part.isEmpty() || part.length > 3) return null
            if (part.length > 1 && part[0] == '0') return null
            if (part.any { it !in '0'..'9' }) return null
            val octet = part.toInt()
            if (octet > 255) return null
            value = (value shl 8) or octet
        }
        return value
    }

    private fun isRfc1918(a: Int): Boolean {
        val first = (a ushr 24) and 0xFF
        val second = (a ushr 16) and 0xFF
        return first == 10 || (first == 172 && second in 16..31) || (first == 192 && second == 168)
    }

    private fun maskOf(prefix: Int): Int = if (prefix <= 0) 0 else if (prefix >= 32) -1 else (-1 shl (32 - prefix))

    private fun contains(subnet: LinkSubnet, address: Int): Boolean {
        if (subnet.prefixLength !in 1..32) return false
        val mask = maskOf(subnet.prefixLength)
        return (subnet.address and mask) == (address and mask)
    }
}
