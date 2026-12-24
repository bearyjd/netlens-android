package com.ventouxlabs.netlens.core.network

import java.net.Inet4Address
import java.net.InetAddress
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [LocalNetworkAccess] for a tool that takes one host, which may be on the LAN or on the internet.
 * Only a LAN target is affected while Android blocks the local network.
 */
class LocalTargetAccess(
    private val localNetworkAccess: LocalNetworkAccess,
    private val interceptionDetector: ProbeInterceptionDetector,
    private val resolve: (String) -> InetAddress,
    private val dispatcher: CoroutineDispatcher,
) {

    @Inject
    constructor(
        localNetworkAccess: LocalNetworkAccess,
        interceptionDetector: ProbeInterceptionDetector,
    ) : this(localNetworkAccess, interceptionDetector, InetAddress::getByName, Dispatchers.IO)

    /** Whether Android blocks the LAN at all, whatever the target. */
    fun isDenied(): Boolean = localNetworkAccess.isDenied()

    /**
     * True when probes of [host] would be dropped, so their failure says nothing about it. Looks
     * nothing up unless access is denied. A name is judged by its first address, which is the one a
     * socket or `ping` given that name goes to.
     *
     * The phone's own addresses, and a target that a VPN carries, are not local network traffic to
     * Android. A name that does not resolve is left to the tool to report.
     */
    suspend fun isBlocked(host: String): Boolean {
        if (!isDenied()) return false
        val address = withContext(dispatcher) {
            try {
                resolve(host)
            } catch (_: Exception) {
                null
            }
        } ?: return false
        if (!isLocalNetworkAddress(address)) return false
        // The literal, so neither question looks the name up again.
        val literal = address.hostAddress ?: return true
        return !interceptionDetector.staysOnThePhone(literal) && !interceptionDetector.routesThroughVpn(literal)
    }
}

/**
 * Private, link-local, unique-local, carrier-grade NAT, multicast or broadcast. [SsrfGuard] also
 * refuses the addresses that mean this phone, which no network permission guards.
 */
internal fun isLocalNetworkAddress(address: InetAddress): Boolean = when {
    address.isLoopbackAddress || address.isAnyLocalAddress -> false
    SsrfGuard.isBlockedAddress(address) || address.isMulticastAddress -> true
    else -> address is Inet4Address && (isCarrierGradeNat(address) || address.address.all { it == 0xFF.toByte() })
}

/** 100.64.0.0/10 (RFC 6598). */
private fun isCarrierGradeNat(address: Inet4Address): Boolean {
    val (first, second) = address.address.map { it.toInt() and 0xFF }
    return first == 100 && second in 64..127
}
