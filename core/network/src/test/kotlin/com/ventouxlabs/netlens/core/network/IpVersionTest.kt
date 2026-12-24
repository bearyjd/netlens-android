package com.ventouxlabs.netlens.core.network

import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IpVersionTest {

    private val lookups = mutableListOf<String>()
    private val names = mapOf(
        "both.example" to listOf("2001:db8::7", "203.0.113.7"),
        "four.example" to listOf("203.0.113.7"),
        "six.example" to listOf("2001:db8::7"),
    )

    private suspend fun lookUp(host: String): List<InetAddress> {
        lookups += host
        return names[host].orEmpty().map(InetAddress::getByName)
    }

    private fun program(host: String, version: IpVersion) = runBlocking { pingProgram(host, version, ::lookUp) }

    private fun lacks(host: String, version: IpVersion) = runBlocking { lacksAddress(host, version, ::lookUp) }

    @Test
    fun `Automatic stays on IPv4 unless the name has only IPv6 addresses`() {
        assertEquals("ping", program("both.example", IpVersion.AUTOMATIC))
        assertEquals("ping", program("four.example", IpVersion.AUTOMATIC))
        assertEquals("ping6", program("six.example", IpVersion.AUTOMATIC))
        assertEquals("ping", program("unknown.example", IpVersion.AUTOMATIC))
    }

    @Test
    fun `a chosen version is used without a lookup`() {
        assertEquals("ping", program("both.example", IpVersion.IPV4))
        assertEquals("ping6", program("both.example", IpVersion.IPV6))
        assertTrue(lookups.isEmpty())
    }

    @Test
    fun `an address decides for itself and is never looked up`() {
        IpVersion.entries.forEach {
            assertEquals("ping", program("203.0.113.7", it))
            assertEquals("ping6", program("2001:db8::7", it))
            assertFalse(lacks("203.0.113.7", it))
            assertFalse(lacks("2001:db8::7", it))
        }
        assertTrue(lookups.isEmpty())
    }

    @Test
    fun `only a name that resolves can lack the chosen version`() {
        assertTrue(lacks("four.example", IpVersion.IPV6))
        assertTrue(lacks("six.example", IpVersion.IPV4))
        assertFalse(lacks("both.example", IpVersion.IPV4))
        assertFalse(lacks("both.example", IpVersion.IPV6))
        assertFalse(lacks("four.example", IpVersion.AUTOMATIC))
        assertFalse(lacks("unknown.example", IpVersion.IPV6))
    }
}
