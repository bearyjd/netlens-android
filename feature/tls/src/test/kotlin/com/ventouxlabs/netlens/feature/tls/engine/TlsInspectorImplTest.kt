package com.ventouxlabs.netlens.feature.tls.engine

import javax.net.ssl.SSLSession
import java.lang.reflect.Proxy
import java.net.Inet6Address
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TlsInspectorImplTest {

    private val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
    private val lookups = mutableListOf<String>()

    private val session = Proxy.newProxyInstance(
        SSLSession::class.java.classLoader,
        arrayOf(SSLSession::class.java),
    ) { _, _, _ -> null } as SSLSession

    /** Stops at the lookup, so an accepted name never reaches the network. */
    private class Resolved : RuntimeException()

    private val stopAtLookup = TlsInspectorImpl {
        lookups += it
        throw Resolved()
    }

    private suspend fun failureFor(host: String): Throwable? =
        runCatching { stopAtLookup.inspect(host, 443) }.exceptionOrNull()

    /** The server name in the ClientHello, read by a local socket that then hangs up. */
    private suspend fun serverNameSentFor(host: String): String? {
        ServerSocket(0, 1, loopback).use { server ->
            val hello = CompletableFuture<ByteArray>()
            thread(isDaemon = true) {
                server.accept().use { client ->
                    val input = client.getInputStream()
                    val header = input.readNBytes(5)
                    val length = (header[3].toInt() and 0xff shl 8) or (header[4].toInt() and 0xff)
                    hello.complete(input.readNBytes(length))
                }
            }
            val inspector = TlsInspectorImpl {
                lookups += it
                loopback
            }
            runCatching { inspector.inspect(host, server.localPort) }
            return serverName(hello.get(5, TimeUnit.SECONDS))
        }
    }

    private fun serverName(clientHello: ByteArray): String? {
        var at = 0
        fun read(bytes: Int): Int = (0 until bytes).fold(0) { value, _ ->
            value shl 8 or (clientHello[at++].toInt() and 0xff)
        }
        fun skipVector(lengthBytes: Int) {
            val length = read(lengthBytes)
            at += length
        }
        at = 4 + 2 + 32 // handshake header, version, random
        skipVector(1) // session id
        skipVector(2) // cipher suites
        skipVector(1) // compression methods
        read(2) // extensions length
        while (at < clientHello.size) {
            val type = read(2)
            val length = read(2)
            if (type != 0) {
                at += length
                continue
            }
            read(2) // list length
            read(1) // name type
            val nameLength = read(2)
            return String(clientHello, at, nameLength, Charsets.US_ASCII)
        }
        return null
    }

    @Test
    fun `a trailing-dot name is looked up as written and given to the socket without the dot`() {
        val inspector = TlsInspectorImpl {
            lookups += it
            loopback
        }

        val address = inspector.socketAddress("nas.example.test.", 443)

        // The socket's TLS layer reads this string for the server name.
        assertEquals("nas.example.test", address.hostString)
        assertEquals(loopback, address.address)
        assertEquals(listOf("nas.example.test."), lookups)
    }

    @Test
    fun `a trailing-dot name that resolves to a link-local address keeps its zone`() {
        val bytes = ByteArray(16).also {
            it[0] = 0xfe.toByte()
            it[1] = 0x80.toByte()
            it[15] = 1
        }
        val inspector = TlsInspectorImpl { Inet6Address.getByAddress(null, bytes, 2) }

        val address = inspector.socketAddress("nas.local.", 443)

        // Address equality ignores the zone, so it is checked on its own.
        assertEquals(2, (address.address as Inet6Address).scopeId)
        assertEquals("nas.local", address.hostString)
    }

    @Test
    fun `the ClientHello for a trailing-dot name carries the name without the dot`() = runTest {
        assertEquals("nas.example.test", serverNameSentFor("nas.example.test."))
    }

    @Test
    fun `one trailing dot is the only addition accepted`() = runTest {
        listOf(
            "nas.local..", "nas..local", ".nas.local", ".", "-nas.local.", "nas-.local.",
            "nas .local.", "nas.local. ", "8.8.8.8.", "1234.", "::1.",
        ).forEach {
            assertTrue(failureFor(it) is IllegalArgumentException, "expected refusal of '$it'")
        }
        assertTrue(lookups.isEmpty())
    }

    @Test
    fun `the length limit does not count the trailing dot`() = runTest {
        val label = "a".repeat(63)
        val longest = "$label.$label.$label.${"a".repeat(61)}"
        assertEquals(253, longest.length)

        assertTrue(failureFor("$longest.") is Resolved)
        assertTrue(failureFor("${longest}a") is IllegalArgumentException)
        assertTrue(failureFor("${longest}a.") is IllegalArgumentException)
    }

    @Test
    fun `the certificate is matched against the name without its dot, and the answer is passed on`() {
        val asked = mutableListOf<String>()

        for (answer in listOf(true, false)) {
            val inspector = TlsInspectorImpl(
                verifier = { host, _ -> asked.add(host); answer },
                resolve = { InetAddress.getLoopbackAddress() },
            )
            assertEquals(answer, inspector.namesHost("example.com.", session))
        }

        assertEquals(listOf("example.com", "example.com"), asked)
    }

    @Test
    fun `an IPv6 address is accepted unless it needs its interface`() = runTest {
        listOf("2001:db8::1", "fd00::1", "::1").forEach { assertTrue(isValidTlsHost(it), it) }
        listOf("fe80::1", "fe80::1%wlan0", "ff02::1", "[2001:db8::1]").forEach {
            assertTrue(failureFor(it) is IllegalArgumentException, "expected refusal of '$it'")
        }
    }

    @Test
    fun `the verifier gets an address in the platform's own spelling`() {
        val asked = mutableListOf<String>()
        val inspector = TlsInspectorImpl(
            verifier = { host, _ -> asked.add(host) },
            resolve = { InetAddress.getLoopbackAddress() },
        )

        listOf("2001:DB8:0::1", "2001:db8::1", "8.8.8.8").forEach { inspector.namesHost(it, session) }

        val platform = InetAddress.getByName("2001:db8::1").hostAddress
        assertEquals(listOf(platform, platform, "8.8.8.8"), asked)
    }
}
