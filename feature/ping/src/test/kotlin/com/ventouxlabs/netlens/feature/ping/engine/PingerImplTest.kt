package com.ventouxlabs.netlens.feature.ping.engine

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class PingerImplTest {

    private val pinger = PingerImpl()

    @Test
    fun `a fully qualified name with one trailing dot is accepted`() {
        listOf("nas.local.", "example.com.", "localhost.", "host1.").forEach {
            assertTrue(isValidPingHost(it), it)
        }
    }

    @Test
    fun `the length limit does not count the trailing dot`() {
        val label = "a".repeat(63)
        val longest = "$label.$label.$label.${"a".repeat(61)}"

        assertTrue(isValidPingHost(longest))
        assertTrue(isValidPingHost("$longest."))
        assertFalse(isValidPingHost("${longest}a"))
        assertFalse(isValidPingHost("${longest}a."))
    }

    @Test
    fun `a trailing dot admits nothing else`() {
        listOf(
            ".", "..", "nas.local..", "nas..local.", ".nas.local.", "nas-.local.", "-nas.local.",
            "nas_1.local.", "nas.local. ", "nas.local.\n", "nas.local./x", "8.8.8.8.", "127.1.", "123.",
        ).forEach { assertFalse(isValidPingHost(it), it) }
    }

    @Test
    fun `an IPv6 address runs ping6 and everything else runs ping`() {
        listOf("2001:db8::1", "fd00::1", "::1").forEach {
            assertTrue(isValidPingHost(it), it)
            assertEquals("ping6", pingProgram(it), it)
        }
        listOf("8.8.8.8", "example.com", "nas.local.").forEach { assertEquals("ping", pingProgram(it), it) }
    }

    @Test
    fun `an IPv6 address that cannot be reached without its interface is refused`() {
        listOf("fe80::1", "fe80::1%wlan0", "ff02::1", "[2001:db8::1]", "::ffff:8.8.8.8").forEach {
            assertFalse(isValidPingHost(it), it)
        }
    }

    @Test
    fun `blank host throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            pinger.ping("", 1).first()
        }
    }

    @Test
    fun `whitespace-only host throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            pinger.ping("   ", 1).first()
        }
    }

    @Test
    fun `host starting with dash throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            pinger.ping("-evil.com", 1).first()
        }
    }

    @Test
    fun `host with shell injection throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            pinger.ping("; rm -rf /", 1).first()
        }
    }

    @Test
    fun `host with spaces throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            pinger.ping("8.8.8.8 && echo pwned", 1).first()
        }
    }

    @Test
    fun `host exceeding 253 chars throws IllegalArgumentException`() = runTest {
        val longHost = "a".repeat(254) + ".com"
        assertThrows<IllegalArgumentException> {
            pinger.ping(longHost, 1).first()
        }
    }

    @Test
    fun `a refused host fails the flow rather than the call that builds it`() = runTest {
        val fixed = pinger.ping("google com", 1)
        val continuous = pinger.pingContinuous("google com")

        assertThrows<IllegalArgumentException> { fixed.first() }
        assertThrows<IllegalArgumentException> { continuous.first() }
    }
}
