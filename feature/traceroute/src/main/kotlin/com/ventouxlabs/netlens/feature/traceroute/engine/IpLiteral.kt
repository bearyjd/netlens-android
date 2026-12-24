package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.core.network.parseIpLiteral
import java.net.Inet4Address
import java.net.InetAddress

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
