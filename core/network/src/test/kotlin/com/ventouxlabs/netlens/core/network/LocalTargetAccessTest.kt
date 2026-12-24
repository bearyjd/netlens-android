package com.ventouxlabs.netlens.core.network

import java.net.InetAddress
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalTargetAccessTest {

    private val lookups = mutableListOf<String>()
    private val names = mapOf(
        "nas.home" to "192.168.1.20",
        "v6.home" to "fd00::20",
        "example.com" to "93.184.216.34",
        "split.home" to "2001:db8::20 192.168.1.20",
    )

    private var ownAddress: String? = null
    private var vpnAddress: String? = null
    private val askedRoutes = mutableListOf<String>()

    // Not the shared fake: core:network-testing depends on this module.
    private val detector = object : ProbeInterceptionDetector {
        override suspend fun isIntercepted(host: String) = error("not needed")
        override suspend fun routesThroughVpn(host: String): Boolean {
            askedRoutes.add(host)
            return host == vpnAddress
        }
        override suspend fun staysOnThePhone(address: String) = address == ownAddress
    }

    private fun blocked(host: String, denied: Boolean = true, version: IpVersion? = null): Boolean = runBlocking {
        LocalTargetAccess(
            localNetworkAccess = object : LocalNetworkAccess {
                override fun isDenied() = denied
            },
            interceptionDetector = detector,
            resolve = {
                lookups.add(it)
                if (it.none { c -> c.isDigit() || c == ':' } && it !in names) throw UnknownHostException(it)
                (names[it] ?: it).split(' ').map(InetAddress::getByName)
            },
            dispatcher = Dispatchers.Unconfined,
        ).isBlocked(host, version)
    }

    @Test
    fun `a name is judged by the address its ping goes to`() {
        assertFalse(blocked("split.home"))
        assertTrue(blocked("split.home", version = IpVersion.AUTOMATIC))
        assertTrue(blocked("split.home", version = IpVersion.IPV4))
        assertFalse(blocked("split.home", version = IpVersion.IPV6))
        assertFalse(blocked("nas.home", version = IpVersion.IPV6))
    }

    @Test
    fun `local addresses are blocked`() {
        listOf(
            "10.0.0.1", "172.16.0.1", "172.31.255.254", "192.168.1.1", "169.254.1.1",
            "100.64.0.1", "100.127.255.254", "224.0.0.251", "239.255.255.250", "255.255.255.255",
            "fe80::1", "fd12:3456::1", "fc00::1", "ff02::fb", "::ffff:192.168.1.1",
        ).forEach { assertTrue(blocked(it), it) }
    }

    @Test
    fun `public addresses and the phone itself are not blocked`() {
        listOf(
            "8.8.8.8", "172.15.0.1", "172.32.0.1", "100.63.255.255", "100.128.0.1", "192.169.0.1",
            "2606:4700:4700::1111", "127.0.0.1", "::1", "0.0.0.0", "::",
        ).forEach { assertFalse(blocked(it), it) }
        ownAddress = "192.168.1.7"
        assertFalse(blocked("192.168.1.7"))
        assertTrue(blocked("192.168.1.1"))
    }

    @Test
    fun `a name is judged by its address and looked up once`() {
        assertTrue(blocked("nas.home"))
        assertEquals(listOf("nas.home"), lookups)
        assertEquals(listOf("192.168.1.20"), askedRoutes)
        assertTrue(blocked("v6.home"))
        assertFalse(blocked("example.com"))
        assertFalse(blocked("missing"))
    }

    @Test
    fun `a private address that a VPN carries is not blocked`() {
        vpnAddress = "100.64.0.9"

        assertFalse(blocked("100.64.0.9"))
        assertTrue(blocked("192.168.1.1"))
    }

    @Test
    fun `nothing is looked up while access is allowed`() {
        assertFalse(blocked("nas.home", denied = false))
        assertFalse(blocked("192.168.1.1", denied = false))
        assertTrue(lookups.isEmpty())
    }
}
