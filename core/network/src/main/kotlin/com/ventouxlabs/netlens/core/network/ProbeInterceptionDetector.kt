package com.ventouxlabs.netlens.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.RouteInfo
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject

/**
 * Detects a VPN that answers probes itself instead of carrying them to their destination.
 *
 * Some on-device VPNs (RethinkDNS is one, issue #236) complete a TCP handshake before they try the
 * destination, and report a ping as answered even when nothing replied. Under one, every address
 * looks alive and every port looks open.
 */
interface ProbeInterceptionDetector {

    /**
     * True when results of probing [host] would be fabricated. Call it with the process bound as it
     * will be for the probes themselves. False when this cannot be determined.
     */
    suspend fun isIntercepted(host: String): Boolean
}

/**
 * Two conditions, both required:
 *
 * 1. Traffic to the target enters a VPN. A VPN that leaves the target alone (split tunnel, excluded
 *    LAN routes, a successful bind to Wi-Fi) cannot answer for it.
 * 2. That VPN completes TCP handshakes with addresses reserved for documentation, which no real host
 *    holds. A VPN that really carries traffic never does, so scanning through one stays possible.
 */
class ProbeInterceptionDetectorImpl internal constructor(
    private val resolve: (String) -> List<InetAddress>,
    private val entersVpn: (InetAddress) -> Boolean,
    private val completesHandshake: (InetSocketAddress) -> Boolean,
    private val dispatcher: CoroutineDispatcher,
) : ProbeInterceptionDetector {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        resolve = { InetAddress.getAllByName(it).toList() },
        entersVpn = { context.trafficEntersVpn(it) },
        completesHandshake = ::tcpHandshakeCompletes,
        dispatcher = Dispatchers.IO,
    )

    override suspend fun isIntercepted(host: String): Boolean = withContext(dispatcher) {
        try {
            val addresses = resolve(host)
            val target = addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull()
            target != null && !target.isLoopbackAddress && entersVpn(target) && unusedAddressesAnswer()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // An unresolvable host or a platform refusal: let the tool itself run and report.
            false
        }
    }

    /** All of them must answer, so one network that really does route a reserved range is not enough. */
    private suspend fun unusedAddressesAnswer(): Boolean = coroutineScope {
        UNUSED_ADDRESSES.map { async { completesHandshake(it) } }.awaitAll().all { it }
    }

    internal companion object {
        /** TEST-NET-2 and TEST-NET-3 (RFC 5737), on the port `isReachable` falls back to. */
        val UNUSED_ADDRESSES = listOf(
            InetSocketAddress("198.51.100.254", 7),
            InetSocketAddress("203.0.113.254", 7),
        )
    }
}

private const val HANDSHAKE_TIMEOUT_MS = 750

private fun tcpHandshakeCompletes(address: InetSocketAddress): Boolean = try {
    Socket().use { it.connect(address, HANDSHAKE_TIMEOUT_MS) }
    true
} catch (_: IOException) {
    false
}

private fun Context.trafficEntersVpn(address: InetAddress): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return false
    val network = cm.boundNetworkForProcess ?: cm.activeNetwork ?: return false
    val capabilities = cm.getNetworkCapabilities(network) ?: return false
    if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return false
    val routes = cm.getLinkProperties(network)?.routes ?: return false
    return routesCover(
        routes.map { RouteSnapshot(it.destination.address, it.destination.prefixLength, it.carriesTraffic()) },
        address,
    )
}

/** From API 33 a VPN can list routes it excludes; those are not `RTN_UNICAST`. */
private fun RouteInfo.carriesTraffic(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || type == RouteInfo.RTN_UNICAST

internal data class RouteSnapshot(val destination: InetAddress, val prefixLength: Int, val carriesTraffic: Boolean)

/** Whether the most specific route matching [address] is one that carries traffic. */
internal fun routesCover(routes: List<RouteSnapshot>, address: InetAddress): Boolean =
    routes
        .filter { it.matches(address) }
        .maxByOrNull { it.prefixLength }
        ?.carriesTraffic == true

private fun RouteSnapshot.matches(address: InetAddress): Boolean {
    val prefix = destination.address
    val target = address.address
    if (prefix.size != target.size) return false
    return (0 until prefixLength).all { bit ->
        val mask = 0x80 ushr (bit % 8)
        (prefix[bit / 8].toInt() and mask) == (target[bit / 8].toInt() and mask)
    }
}
