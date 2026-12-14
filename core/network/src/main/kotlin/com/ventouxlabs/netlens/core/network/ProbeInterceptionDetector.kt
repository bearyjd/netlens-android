package com.ventouxlabs.netlens.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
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
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import javax.inject.Inject
import javax.net.SocketFactory

/**
 * Detects a VPN that answers probes itself instead of carrying them to their destination.
 *
 * Some on-device VPNs (RethinkDNS is one, issue #236) complete a TCP handshake before they try the
 * destination, and report a ping as answered when nothing replied. Under one, every address looks
 * alive and every port looks open.
 *
 * Both answers describe **unbound** traffic, which takes the app's default network, whatever the
 * process happens to be bound to while the check runs: a binding belongs to whoever made it and can
 * end at any moment, and a child process such as `ping` never inherits it. A caller that holds a
 * successful LAN binding for its whole probe run therefore does not need to ask.
 *
 * Addresses delivered without leaving the phone (loopback and the phone's own interface addresses)
 * are never reported.
 *
 * Limit on Android 10 to 12L (API 29-32): the type of a route cannot be read there, so a route that
 * a VPN lists only to block it is read as one it carries. Android adds such a route for the address
 * family a VPN neither handles nor lets through. [routesThroughVpn] is then true for a target of
 * that family, which in fact goes nowhere. [isIntercepted] is unaffected in that case, because its
 * test connections are blocked too.
 */
interface ProbeInterceptionDetector {

    /**
     * True when results of probing [host] without a network binding would be fabricated, for any of
     * the addresses it resolves to. False when this cannot be determined.
     */
    suspend fun isIntercepted(host: String): Boolean

    /**
     * True when unbound traffic to any address of [host] goes into a VPN, whether or not that VPN
     * answers probes itself. Reads routes only and connects to nothing. False when this cannot be
     * determined.
     */
    suspend fun routesThroughVpn(host: String): Boolean

    /**
     * True when [address], an IP address literal, is delivered without leaving the phone, so neither
     * question above applies to it. False when this cannot be determined.
     */
    suspend fun staysOnThePhone(address: String): Boolean
}

/**
 * IPv4 addresses reserved for documentation (TEST-NET-2 and TEST-NET-3, RFC 5737). No real host holds
 * them, so whatever answers a probe to them made the answer up.
 */
val UNUSED_IPV4_HOSTS: List<String> = listOf("198.51.100.254", "203.0.113.254")

/**
 * [ProbeInterceptionDetector.isIntercepted] for a whole IPv4 range: true when it holds for most of
 * the range's [spreadHostAddresses], so that one host which a VPN excludes or routes specially
 * neither blocks nor passes the range. The phone's own addresses get no say: in a /30 one of the
 * two hosts can be the phone, which would otherwise leave no possible majority.
 */
suspend fun ProbeInterceptionDetector.isRangeIntercepted(ip: String, prefixLength: Int): Boolean =
    holdsForMost(spreadHostAddresses(ip, prefixLength)) { isIntercepted(it) }

/**
 * Whether a VPN that carries [host] also makes up ping replies. [ProbeInterceptionDetector.isIntercepted]
 * judges a VPN by the TCP connections it completes, and a VPN can answer ICMP without doing that.
 * So where [host] goes into a VPN, [replies] also pings addresses nothing can hold. All of them must
 * reply, and be carried by the VPN themselves. A tool whose results come from ping asks both.
 */
suspend fun ProbeInterceptionDetector.fakesPingReplies(
    host: String,
    replies: suspend (address: String) -> Boolean,
): Boolean {
    if (!routesThroughVpn(host)) return false
    if (!UNUSED_IPV4_HOSTS.all { routesThroughVpn(it) }) return false
    return coroutineScope { UNUSED_IPV4_HOSTS.map { async { replies(it) } }.awaitAll().all { it } }
}

/** [ProbeInterceptionDetector.routesThroughVpn] for a whole IPv4 range, decided as in [isRangeIntercepted]. */
suspend fun ProbeInterceptionDetector.routesRangeThroughVpn(ip: String, prefixLength: Int): Boolean =
    holdsForMost(spreadHostAddresses(ip, prefixLength)) { routesThroughVpn(it) }

/**
 * True when [check] holds for more than half of those [hosts] that are not the phone itself. The
 * checks run concurrently.
 */
private suspend fun ProbeInterceptionDetector.holdsForMost(
    hosts: List<String>,
    check: suspend (String) -> Boolean,
): Boolean = coroutineScope {
    val others = hosts.filterNot { staysOnThePhone(it) }
    val verdicts = others.map { async { check(it) } }.awaitAll()
    verdicts.count { it } * 2 > verdicts.size
}

/** One network as the check sees it. Lookups and connections go to it, not to the process binding. */
internal interface EvaluatedNetwork {
    val isVpn: Boolean
    val routes: List<RouteSnapshot>
    fun resolve(host: String): List<InetAddress>
    fun completesHandshake(address: InetSocketAddress): Boolean
}

/**
 * [ProbeInterceptionDetector.isIntercepted] needs both of these, for one address family:
 *
 * 1. Traffic to the target enters a VPN. A VPN that leaves the target alone (split tunnel, excluded
 *    LAN routes) cannot answer for it.
 * 2. That VPN completes TCP handshakes with addresses reserved for documentation, which no real host
 *    holds. A VPN that really carries traffic never does, so scanning through one stays possible.
 *    These test addresses must be routed into the VPN themselves, or the answer is unknown. A
 *    split-tunnel VPN that carries the target but not them is therefore not detected.
 */
class ProbeInterceptionDetectorImpl internal constructor(
    private val defaultNetwork: () -> EvaluatedNetwork?,
    private val ownAddresses: () -> Set<InetAddress>,
    private val dispatcher: CoroutineDispatcher,
) : ProbeInterceptionDetector {

    @Inject
    constructor(@ApplicationContext context: Context) : this(
        defaultNetwork = context::defaultNetwork,
        ownAddresses = ::interfaceAddresses,
        dispatcher = Dispatchers.IO,
    )

    override suspend fun isIntercepted(host: String): Boolean = determine {
        val network = defaultNetwork() ?: return@determine false
        network.addressesInVpn(host)
            .map(::unusedAddressesLike)
            .distinct()
            .any { network.answersForAll(it) }
    }

    override suspend fun routesThroughVpn(host: String): Boolean = determine {
        defaultNetwork()?.addressesInVpn(host)?.isNotEmpty() == true
    }

    override suspend fun staysOnThePhone(address: String): Boolean = determine {
        InetAddress.getByName(address).staysOnThePhone(ownAddresses())
    }

    private suspend fun determine(check: suspend () -> Boolean): Boolean = withContext(dispatcher) {
        try {
            check()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // An unresolvable host or a platform refusal: let the tool itself run and report.
            false
        }
    }

    /** The addresses of [host] that unbound traffic would send into this network's VPN. */
    private fun EvaluatedNetwork.addressesInVpn(host: String): List<InetAddress> {
        if (!isVpn) return emptyList()
        val own = ownAddresses()
        return resolve(host).filter { !it.staysOnThePhone(own) && routesCover(routes, it) }
    }

    /** All of them must answer, so one network that really does route a reserved range is not enough. */
    private suspend fun EvaluatedNetwork.answersForAll(unused: List<InetSocketAddress>): Boolean {
        // A test address the VPN does not carry says nothing about what the VPN does.
        if (!unused.all { routesCover(routes, it.address) }) return false
        return coroutineScope { unused.map { async { completesHandshake(it) } }.awaitAll().all { it } }
    }

    internal companion object {
        /** [UNUSED_IPV4_HOSTS] on the port `isReachable` falls back to. */
        val UNUSED_IPV4_ADDRESSES = UNUSED_IPV4_HOSTS.map { InetSocketAddress(it, 7) }

        /** Two ends of the IPv6 documentation range, 2001:db8::/32 (RFC 3849). */
        val UNUSED_IPV6_ADDRESSES = listOf(
            InetSocketAddress("2001:db8::fffe", 7),
            InetSocketAddress("2001:db8:ffff:ffff::fffe", 7),
        )
    }
}

private fun unusedAddressesLike(target: InetAddress): List<InetSocketAddress> =
    if (target is Inet6Address) {
        ProbeInterceptionDetectorImpl.UNUSED_IPV6_ADDRESSES
    } else {
        ProbeInterceptionDetectorImpl.UNUSED_IPV4_ADDRESSES
    }

private fun InetAddress.staysOnThePhone(own: Set<InetAddress>): Boolean =
    isLoopbackAddress || isAnyLocalAddress || this in own

/** Every address held by one of the phone's interfaces. */
private fun interfaceAddresses(): Set<InetAddress> =
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .flatMap { it.inetAddresses.toList() }
        .toSet()

private const val HANDSHAKE_TIMEOUT_MS = 750

internal fun tcpHandshakeCompletes(sockets: SocketFactory, address: InetSocketAddress): Boolean = try {
    sockets.createSocket().use { it.connect(address, HANDSHAKE_TIMEOUT_MS) }
    true
} catch (_: IOException) {
    false
}

/**
 * The app's default network, which unbound sockets use. `bindProcessToNetwork` is state inside this
 * process only, while `activeNetwork` is answered by the system from the app's uid, so a binding held
 * elsewhere in the app does not change what this returns.
 */
private fun Context.defaultNetwork(): EvaluatedNetwork? {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return null
    val network = cm.activeNetwork ?: return null
    val capabilities = cm.getNetworkCapabilities(network) ?: return null
    val routes = cm.getLinkProperties(network)?.routes ?: return null
    return AndroidEvaluatedNetwork(
        network = network,
        isVpn = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN),
        routes = routes.map {
            RouteSnapshot(it.destination.address, it.destination.prefixLength, it.carriesTraffic())
        },
    )
}

/** Names both the resolver and the sockets explicitly: the process may be bound elsewhere meanwhile. */
private class AndroidEvaluatedNetwork(
    private val network: Network,
    override val isVpn: Boolean,
    override val routes: List<RouteSnapshot>,
) : EvaluatedNetwork {
    override fun resolve(host: String): List<InetAddress> = network.getAllByName(host).toList()

    override fun completesHandshake(address: InetSocketAddress): Boolean =
        tcpHandshakeCompletes(network.socketFactory, address)
}

/**
 * From API 33 a VPN can list routes it excludes; those are not `RTN_UNICAST`. Below that the type is
 * not readable, so every listed route counts (see [ProbeInterceptionDetector]).
 */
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
