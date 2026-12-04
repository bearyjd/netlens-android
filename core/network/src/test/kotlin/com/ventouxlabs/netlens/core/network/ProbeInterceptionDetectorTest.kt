package com.ventouxlabs.netlens.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.UnknownHostException
import java.util.Collections
import javax.net.SocketFactory

class ProbeInterceptionDetectorTest {

    private val probed: MutableList<InetSocketAddress> = Collections.synchronizedList(mutableListOf())
    private val resolved: MutableList<String> = mutableListOf()

    private val ipv4Everything = route("0.0.0.0", 0)
    private val ipv6Everything = route("::", 0)

    private fun detector(
        isVpn: Boolean = true,
        routes: List<RouteSnapshot> = listOf(ipv4Everything, ipv6Everything),
        answers: (InetSocketAddress) -> Boolean = { true },
        resolve: (String) -> List<InetAddress> = { listOf(InetAddress.getByName(it)) },
        ownAddresses: Set<InetAddress> = emptySet(),
    ): ProbeInterceptionDetectorImpl {
        val network = object : EvaluatedNetwork {
            override val isVpn = isVpn
            override val routes = routes
            override fun resolve(host: String): List<InetAddress> {
                resolved.add(host)
                return resolve(host)
            }
            override fun completesHandshake(address: InetSocketAddress): Boolean {
                probed.add(address)
                return answers(address)
            }
        }
        return ProbeInterceptionDetectorImpl(
            defaultNetwork = { network },
            ownAddresses = { ownAddresses },
            dispatcher = Dispatchers.Unconfined,
        )
    }

    private fun addresses(vararg literals: String): (String) -> List<InetAddress> =
        { literals.map(InetAddress::getByName) }

    private val ipv4Unused = ProbeInterceptionDetectorImpl.UNUSED_IPV4_ADDRESSES
    private val ipv6Unused = ProbeInterceptionDetectorImpl.UNUSED_IPV6_ADDRESSES

    @Test
    fun `a VPN that answers for unused addresses is intercepting`() = runBlocking {
        assertTrue(detector().isIntercepted("192.168.1.1"))
        assertEquals(ipv4Unused.toSet(), probed.toSet())
    }

    @Test
    fun `a VPN that really carries traffic is not intercepting`() = runBlocking {
        assertFalse(detector(answers = { false }).isIntercepted("10.20.0.1"))
    }

    @Test
    fun `one answering reserved range is not enough`() = runBlocking {
        val first = ipv4Unused.first()

        assertFalse(detector(answers = { it == first }).isIntercepted("192.168.1.1"))
    }

    @Test
    fun `a default network that is not a VPN is never probed or resolved on`() = runBlocking {
        val detector = detector(isVpn = false)

        assertFalse(detector.isIntercepted("192.168.1.1"))
        assertFalse(detector.routesThroughVpn("192.168.1.1"))
        assertTrue(probed.isEmpty())
        assertTrue(resolved.isEmpty())
    }

    @Test
    fun `a target the VPN does not carry is never probed for interception`() = runBlocking {
        val routes = listOf(route("0.0.0.0", 0), route("192.168.0.0", 16, carries = false))

        assertFalse(detector(routes = routes).isIntercepted("192.168.1.1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `no default network is unknown`() = runBlocking {
        val detector = ProbeInterceptionDetectorImpl(
            defaultNetwork = { null },
            ownAddresses = { emptySet() },
            dispatcher = Dispatchers.Unconfined,
        )

        assertFalse(detector.isIntercepted("192.168.1.1"))
        assertFalse(detector.routesThroughVpn("192.168.1.1"))
    }

    @Test
    fun `loopback and the wildcard address are never intercepted`() = runBlocking {
        for (host in listOf("127.0.0.1", "::1", "0.0.0.0", "::")) {
            assertFalse(detector().isIntercepted(host), host)
            assertFalse(detector().routesThroughVpn(host), host)
        }
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `the phone's own addresses are delivered locally, so they are never intercepted`() = runBlocking {
        val own = setOf(InetAddress.getByName("192.168.1.20"), InetAddress.getByName("fd00::20"))

        for (host in listOf("192.168.1.20", "fd00::20")) {
            assertFalse(detector(ownAddresses = own).isIntercepted(host), host)
            assertFalse(detector(ownAddresses = own).routesThroughVpn(host), host)
        }
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `a neighbour of the phone's own address is still checked`() = runBlocking {
        val own = setOf(InetAddress.getByName("192.168.1.20"))

        assertTrue(detector(ownAddresses = own).isIntercepted("192.168.1.21"))
    }

    @Test
    fun `an IPv6 target is tested with IPv6 documentation addresses`() = runBlocking {
        assertTrue(detector().isIntercepted("fd00::1"))

        assertEquals(ipv6Unused.toSet(), probed.toSet())
    }

    @Test
    fun `an intercepted IPv6 address is found beside an IPv4 address the VPN leaves alone`() = runBlocking {
        val routes = listOf(ipv6Everything)

        val intercepted = detector(routes = routes, resolve = addresses("192.168.1.5", "fd00::5"))
            .isIntercepted("nas.local")

        assertTrue(intercepted)
        assertEquals(ipv6Unused.toSet(), probed.toSet())
    }

    @Test
    fun `an IPv6 address the VPN answers for counts even when its IPv4 side is honest`() = runBlocking {
        val detector = detector(answers = { it in ipv6Unused }, resolve = addresses("192.168.1.5", "fd00::5"))

        assertTrue(detector.isIntercepted("nas.local"))
    }

    @Test
    fun `every address of a name is checked, not only the first of a family`() = runBlocking {
        val routes = listOf(route("10.0.0.0", 8), route("198.51.100.0", 24), route("203.0.113.0", 24))
        val detector = detector(routes = routes, resolve = addresses("192.168.1.5", "10.0.0.5"))

        assertTrue(detector.isIntercepted("nas.local"))
    }

    @Test
    fun `addresses of one family share one round of test connections`() = runBlocking {
        detector(answers = { false }, resolve = addresses("10.0.0.5", "10.0.0.6")).isIntercepted("nas.local")

        assertEquals(ipv4Unused.size, probed.size)
    }

    @Test
    fun `test addresses outside the VPN leave the answer unknown`() = runBlocking {
        val lanOnly = listOf(route("192.168.0.0", 16), route("fd00::", 8))

        assertFalse(detector(routes = lanOnly).isIntercepted("192.168.1.1"))
        assertFalse(detector(routes = lanOnly).isIntercepted("fd00::1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `every test address of the family must be inside the VPN`() = runBlocking {
        val routes = listOf(route("192.168.0.0", 16), route("198.51.100.0", 24))

        assertFalse(detector(routes = routes).isIntercepted("192.168.1.1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `a test address the VPN excludes leaves the answer unknown`() = runBlocking {
        val routes = listOf(ipv4Everything, route("203.0.113.0", 24, carries = false))

        assertFalse(detector(routes = routes).isIntercepted("192.168.1.1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `an unresolvable host is left for the tool to report`() = runBlocking {
        val detector = detector(resolve = { throw UnknownHostException(it) })

        assertFalse(detector.isIntercepted("nope.invalid"))
        assertFalse(detector.routesThroughVpn("nope.invalid"))
    }

    @Test
    fun `a platform refusal does not block the tool`() = runBlocking {
        val detector = detector(answers = { throw SecurityException() })

        assertFalse(detector.isIntercepted("192.168.1.1"))
    }

    @Test
    fun `an honest VPN still carries the target, and asking connects to nothing`() = runBlocking {
        assertTrue(detector(answers = { false }).routesThroughVpn("192.168.1.1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `the route question needs no test addresses inside the VPN`() = runBlocking {
        assertTrue(detector(routes = listOf(route("192.168.0.0", 16))).routesThroughVpn("192.168.1.1"))
    }

    @Test
    fun `a target the VPN leaves out does not go through it`() = runBlocking {
        val routes = listOf(route("0.0.0.0", 0), route("192.168.0.0", 16, carries = false))

        assertFalse(detector(routes = routes).routesThroughVpn("192.168.1.1"))
    }

    @Test
    fun `any one address going through the VPN is enough`() = runBlocking {
        val detector = detector(routes = listOf(ipv6Everything), resolve = addresses("192.168.1.5", "fd00::5"))

        assertTrue(detector.routesThroughVpn("nas.local"))
    }

    private val testRanges = listOf(route("198.51.100.0", 24), route("203.0.113.0", 24))

    @Test
    fun `one host the VPN leaves out does not pass a whole range`() = runBlocking {
        val detector = detector(routes = listOf(ipv4Everything, route("192.168.1.1", 32, carries = false)))

        assertFalse(detector.isIntercepted("192.168.1.1"))
        assertTrue(detector.isRangeIntercepted("192.168.1.0", 24))
        assertTrue(detector.routesRangeThroughVpn("192.168.1.0", 24))
    }

    @Test
    fun `one host routed into the VPN does not block a whole range`() = runBlocking {
        val detector = detector(routes = testRanges + route("192.168.1.1", 32))

        assertTrue(detector.isIntercepted("192.168.1.1"))
        assertFalse(detector.isRangeIntercepted("192.168.1.0", 24))
        assertFalse(detector.routesRangeThroughVpn("192.168.1.0", 24))
    }

    @Test
    fun `a range is decided by most of the hosts spread across it`() = runBlocking {
        val lowerHalf = detector(routes = testRanges + route("192.168.1.0", 25))

        assertTrue(lowerHalf.isRangeIntercepted("192.168.1.0", 24))
        assertTrue(lowerHalf.routesRangeThroughVpn("192.168.1.0", 24))
    }

    @Test
    fun `the phone's own address among the hosts does not pass the range`() = runBlocking {
        val detector = detector(ownAddresses = setOf(InetAddress.getByName("10.111.222.1")))

        assertTrue(detector.isRangeIntercepted("10.111.222.1", 24))
    }

    @Test
    fun `the other host of a two-host range decides when one is the phone`() = runBlocking {
        for (own in listOf("10.111.222.1", "10.111.222.2")) {
            val detector = detector(ownAddresses = setOf(InetAddress.getByName(own)))

            assertTrue(detector.isRangeIntercepted(own, 30), own)
            assertTrue(detector.routesRangeThroughVpn(own, 30), own)
        }
    }

    @Test
    fun `a two-host range is not reported when the host beside the phone is left out`() = runBlocking {
        val detector = detector(
            routes = testRanges + route("10.111.222.1", 32),
            ownAddresses = setOf(InetAddress.getByName("10.111.222.1")),
        )

        assertFalse(detector.isRangeIntercepted("10.111.222.1", 30))
        assertFalse(detector.routesRangeThroughVpn("10.111.222.1", 30))
    }

    @Test
    fun `an honest VPN carries a range without intercepting it`() = runBlocking {
        val detector = detector(answers = { false })

        assertFalse(detector.isRangeIntercepted("192.168.1.0", 24))
        assertTrue(detector.routesRangeThroughVpn("192.168.1.0", 24))
    }

    @Test
    fun `a handshake is attempted on a socket from the given factory`() {
        val sockets = RecordingSocketFactory()
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val completed = tcpHandshakeCompletes(sockets, InetSocketAddress("127.0.0.1", server.localPort))

            assertTrue(completed)
        }
        assertEquals(1, sockets.created.size)
        assertTrue(sockets.created.single().isClosed)
    }

    @Test
    fun `a refused handshake does not complete`() {
        val port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

        assertFalse(tcpHandshakeCompletes(RecordingSocketFactory(), InetSocketAddress("127.0.0.1", port)))
    }

    @Test
    fun `a socket the network refuses to bind does not complete a handshake`() {
        val refusing = object : RecordingSocketFactory() {
            override fun createSocket(): Socket = throw SocketException("EPERM")
        }

        assertFalse(tcpHandshakeCompletes(refusing, InetSocketAddress("127.0.0.1", 7)))
    }

    /** Only the unconnected form is allowed: the others connect before a timeout can be applied. */
    private open class RecordingSocketFactory : SocketFactory() {
        val created = mutableListOf<Socket>()
        override fun createSocket(): Socket = Socket().also(created::add)
        override fun createSocket(host: String, port: Int): Socket = error("unused")
        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            error("unused")
        override fun createSocket(host: InetAddress, port: Int): Socket = error("unused")
        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            error("unused")
    }

    private fun route(destination: String, prefix: Int, carries: Boolean = true) =
        RouteSnapshot(InetAddress.getByName(destination), prefix, carries)

    private fun covers(routes: List<RouteSnapshot>, address: String) =
        routesCover(routes, InetAddress.getByName(address))

    @Test
    fun `a default route covers every address of its family only`() {
        val routes = listOf(route("0.0.0.0", 0))

        assertTrue(covers(routes, "192.168.1.1"))
        assertFalse(covers(routes, "2001:db8::1"))
    }

    @Test
    fun `routes that leave out private ranges do not cover the LAN`() {
        val routes = listOf(route("0.0.0.0", 5), route("8.0.0.0", 7), route("11.0.0.0", 8))

        assertTrue(covers(routes, "8.8.8.8"))
        assertFalse(covers(routes, "10.0.0.1"))
        assertFalse(covers(routes, "192.168.1.1"))
    }

    @Test
    fun `the prefix is compared bit by bit`() {
        val routes = listOf(route("172.16.0.0", 12))

        assertTrue(covers(routes, "172.31.255.255"))
        assertFalse(covers(routes, "172.32.0.0"))
    }

    @Test
    fun `a more specific excluded route wins over the default route`() {
        val routes = listOf(route("0.0.0.0", 0), route("192.168.0.0", 16, carries = false))

        assertFalse(covers(routes, "192.168.1.1"))
        assertTrue(covers(routes, "8.8.8.8"))
    }

    @Test
    fun `no routes cover nothing`() {
        assertFalse(covers(emptyList(), "192.168.1.1"))
    }
}
