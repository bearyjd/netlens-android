package com.ventouxlabs.netlens.core.scan.engine

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket

class PortScannerImplTest {

    private val scanner = PortScannerImpl()

    @Test
    fun `too many ports throws IllegalArgumentException`() = runTest {
        val ports = (1..10_001).toList()
        assertThrows<IllegalArgumentException> {
            scanner.scan("example.com", ports, 1000).toList()
        }
    }

    @Test
    fun `exactly 10000 ports does not throw validation error`() = runTest {
        val ports = (1..10_000).toList()
        try {
            scanner.scan("127.0.0.1", ports, 1).toList()
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (_: Exception) {
            // I/O failure expected, validation passed
        }
    }

    @Test
    fun `port 0 throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            scanner.scan("example.com", listOf(0), 1000).toList()
        }
    }

    @Test
    fun `port 65536 throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            scanner.scan("example.com", listOf(65536), 1000).toList()
        }
    }

    @Test
    fun `port 65535 is valid`() = runTest {
        try {
            scanner.scan("127.0.0.1", listOf(65535), 1).toList()
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (_: Exception) {
            // I/O failure expected, validation passed
        }
    }

    // No ports are asked for, so these check the host and open no socket.
    @Test
    fun `a fully qualified name with one trailing dot is accepted`() = runTest {
        listOf("nas.local.", "example.com.", "localhost.").forEach {
            scanner.scan(it, emptyList(), 1).toList()
        }
    }

    @Test
    fun `a trailing dot admits nothing else`() = runTest {
        listOf(
            ".", "..", "nas.local..", "nas..local.", ".nas.local.", "nas-.local.", "-nas.local.",
            "nas_1.local.", "nas.local. ", "nas.local.\n", "nas.local./x", "8.8.8.8.", "127.1.", "123.",
        ).forEach {
            assertThrows<IllegalArgumentException>(it) { scanner.scan(it, emptyList(), 1).toList() }
        }
    }

    @Test
    fun `an IPv6 address is accepted unless it needs its interface`() = runTest {
        listOf("2001:db8::1", "fd00::1", "::1").forEach { scanner.scan(it, emptyList(), 1).toList() }
        listOf("fe80::1", "fe80::1%wlan0", "ff02::1", "[::1]", "::1.").forEach {
            assertThrows<IllegalArgumentException>(it) { scanner.scan(it, emptyList(), 1).toList() }
        }
    }

    @Test
    fun `an open port is found over IPv6`() = runTest {
        val server = try {
            ServerSocket(0, 1, InetAddress.getByName("::1"))
        } catch (_: IOException) {
            null
        }
        assumeTrue(server != null, "this machine has no IPv6 loopback")
        server!!.use {
            assertTrue(scanner.scan("::1", listOf(it.localPort), 1000).toList().single().isOpen)
        }
    }

    @Test
    fun `blank host throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            scanner.scan("", listOf(80), 1000).toList()
        }
    }

    @Test
    fun `host starting with dash throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            scanner.scan("-evil.com", listOf(80), 1000).toList()
        }
    }

    @Test
    fun `host with shell injection throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            scanner.scan("; rm -rf /", listOf(80), 1000).toList()
        }
    }

    @Test
    fun `host with backticks throws IllegalArgumentException`() = runTest {
        assertThrows<IllegalArgumentException> {
            scanner.scan("`whoami`.evil.com", listOf(80), 1000).toList()
        }
    }
}
