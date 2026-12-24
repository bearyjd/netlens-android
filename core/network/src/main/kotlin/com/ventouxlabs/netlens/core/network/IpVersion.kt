package com.ventouxlabs.netlens.core.network

import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

/** Which addresses of a name a ping goes to. It does not apply to a host that is itself an address. */
enum class IpVersion {
    /** IPv4 when the name has an IPv4 address, otherwise IPv6. */
    AUTOMATIC,
    IPV4,
    IPV6,
    ;

    /** The address a ping goes to, null when none of [addresses] is of this version. */
    internal fun pick(addresses: List<InetAddress>): InetAddress? = when (this) {
        AUTOMATIC -> addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
        IPV4 -> addresses.firstOrNull { it is Inet4Address }
        IPV6 -> addresses.firstOrNull { it is Inet6Address }
    }
}

/**
 * The program that can reach [host]. Android's `ping` knows only IPv4 and calls an IPv6 address an
 * unknown host; `ping6` is a separate program with the same options and output. A name that does not
 * resolve goes to `ping`, which reports it.
 */
suspend fun pingProgram(
    host: String,
    version: IpVersion,
    lookUp: suspend (String) -> List<InetAddress> = ::lookUpAddresses,
): String {
    val sixth = when {
        isIpv6Target(host) -> true
        parseIpLiteral(host) != null -> false
        version != IpVersion.AUTOMATIC -> version == IpVersion.IPV6
        else -> version.pick(lookUp(host)) is Inet6Address
    }
    return if (sixth) "ping6" else "ping"
}

/**
 * True when [host] is a name that resolves, but to no address of the [version] the user chose. Its
 * pings would all fail, which looks like loss. Android leaves IPv6 addresses out of the answer on a
 * network without IPv6, so this is about the network as well as the name.
 */
suspend fun lacksAddress(
    host: String,
    version: IpVersion,
    lookUp: suspend (String) -> List<InetAddress> = ::lookUpAddresses,
): Boolean {
    if (version == IpVersion.AUTOMATIC || parseIpLiteral(host) != null) return false
    val addresses = lookUp(host)
    return addresses.isNotEmpty() && version.pick(addresses) == null
}

/**
 * Every address of [host], empty when it does not resolve. A lookup cannot be interrupted, so it is
 * left to finish by itself when the caller is cancelled: Stop must not wait for a silent DNS server.
 */
suspend fun lookUpAddresses(host: String): List<InetAddress> =
    CoroutineScope(Dispatchers.IO).async {
        try {
            InetAddress.getAllByName(host).toList()
        } catch (_: IOException) {
            emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }.await()
