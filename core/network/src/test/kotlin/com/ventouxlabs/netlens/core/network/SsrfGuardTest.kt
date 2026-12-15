package com.ventouxlabs.netlens.core.network

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SsrfGuardTest {

    @Test
    fun `localhost returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("localhost"))
    }

    @Test
    fun `localhost is case insensitive`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("LOCALHOST"))
        assertTrue(SsrfGuard.isPrivateOrLoopback("LocalHost"))
    }

    @Test
    fun `127_0_0_1 loopback returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("127.0.0.1"))
    }

    @Test
    fun `10_0_0_1 RFC1918 returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("10.0.0.1"))
    }

    @Test
    fun `192_168_1_1 RFC1918 returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("192.168.1.1"))
    }

    @Test
    fun `172_16_0_1 RFC1918 returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("172.16.0.1"))
    }

    @Test
    fun `IPv6 loopback returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("::1"))
    }

    @Test
    fun `unresolvable host returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("this.host.does.not.exist.invalid"))
    }

    @Test
    fun `public IP 8_8_8_8 returns false`() {
        assertFalse(SsrfGuard.isPrivateOrLoopback("8.8.8.8"))
    }

    @Test
    fun `link-local 169_254_1_1 returns true`() {
        assertTrue(SsrfGuard.isPrivateOrLoopback("169.254.1.1"))
    }

    @Test
    fun `the unspecified addresses are blocked`() {
        for (host in listOf("0.0.0.0", "::", "[::]", "::ffff:0.0.0.0")) {
            assertTrue(SsrfGuard.isPrivateOrLoopback(host), host)
            assertNull(SsrfGuard.resolveIfPublic(host), host)
        }
    }

    @Test
    fun `resolveIfPublic returns null for localhost`() {
        assertNull(SsrfGuard.resolveIfPublic("localhost"))
    }

    @Test
    fun `resolveIfPublic returns null for private addresses`() {
        assertNull(SsrfGuard.resolveIfPublic("127.0.0.1"))
        assertNull(SsrfGuard.resolveIfPublic("10.0.0.1"))
        assertNull(SsrfGuard.resolveIfPublic("192.168.1.1"))
        assertNull(SsrfGuard.resolveIfPublic("172.16.0.1"))
    }

    @Test
    fun `resolveIfPublic returns null for unresolvable host`() {
        assertNull(SsrfGuard.resolveIfPublic("this.host.does.not.exist.invalid"))
    }

    @Test
    fun `resolveIfPublic returns resolved address for public IP`() {
        val result = SsrfGuard.resolveIfPublic("8.8.8.8")
        assertNotNull(result)
        assertEquals("8.8.8.8", result?.first()?.hostAddress)
    }
}
