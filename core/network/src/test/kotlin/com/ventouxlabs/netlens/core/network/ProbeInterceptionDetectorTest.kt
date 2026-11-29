package com.ventouxlabs.netlens.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.UnknownHostException
import java.util.Collections

class ProbeInterceptionDetectorTest {

    private val probed: MutableList<InetSocketAddress> = Collections.synchronizedList(mutableListOf())

    private fun detector(
        entersVpn: (InetAddress) -> Boolean = { true },
        answers: (InetSocketAddress) -> Boolean = { true },
        resolve: (String) -> List<InetAddress> = { listOf(InetAddress.getByName(it)) },
    ) = ProbeInterceptionDetectorImpl(
        resolve = resolve,
        entersVpn = entersVpn,
        completesHandshake = {
            probed.add(it)
            answers(it)
        },
        dispatcher = Dispatchers.Unconfined,
    )

    @Test
    fun `a VPN that answers for unused addresses is intercepting`() = runBlocking {
        assertTrue(detector().isIntercepted("192.168.1.1"))
    }

    @Test
    fun `a VPN that really carries traffic is not intercepting`() = runBlocking {
        assertFalse(detector(answers = { false }).isIntercepted("10.20.0.1"))
    }

    @Test
    fun `one answering reserved range is not enough`() = runBlocking {
        val first = ProbeInterceptionDetectorImpl.UNUSED_ADDRESSES.first()

        assertFalse(detector(answers = { it == first }).isIntercepted("192.168.1.1"))
    }

    @Test
    fun `a target the VPN does not carry is never probed for interception`() = runBlocking {
        assertFalse(detector(entersVpn = { false }).isIntercepted("192.168.1.1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `loopback is never intercepted`() = runBlocking {
        assertFalse(detector().isIntercepted("127.0.0.1"))
        assertTrue(probed.isEmpty())
    }

    @Test
    fun `the IPv4 address of a name decides, since that is what the tools probe`() = runBlocking {
        val v6 = InetAddress.getByName("2001:db8::1")
        val v4 = InetAddress.getByName("192.168.1.5")
        val checked = mutableListOf<InetAddress>()

        detector(entersVpn = { checked.add(it) }, resolve = { listOf(v6, v4) }).isIntercepted("nas.local")

        assertEquals(listOf(v4), checked)
    }

    @Test
    fun `an unresolvable host is left for the tool to report`() = runBlocking {
        assertFalse(detector(resolve = { throw UnknownHostException(it) }).isIntercepted("nope.invalid"))
    }

    @Test
    fun `a platform refusal does not block the tool`() = runBlocking {
        assertFalse(detector(entersVpn = { throw SecurityException() }).isIntercepted("192.168.1.1"))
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
