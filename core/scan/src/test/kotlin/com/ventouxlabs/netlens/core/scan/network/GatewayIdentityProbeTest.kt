package com.ventouxlabs.netlens.core.scan.network

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import javax.net.ssl.ExtendedSSLSession
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

class GatewayIdentityProbeTest {
    private val servers = mutableListOf<AutoCloseable>()

    @AfterEach
    fun stop() = servers.forEach { it.close() }

    /** A server on loopback answering with [keystore]'s certificate, or plain garbage / silence when that is null. */
    private inner class Server(private val keystore: String?, private val silent: Boolean = false) : AutoCloseable {
        val accepts = AtomicInteger()
        val requestedNames = CopyOnWriteArrayList<Int>()
        val bytesAfterHandshake = CopyOnWriteArrayList<Int>()
        private val socket: ServerSocket = if (keystore != null) tlsServerSocket(keystore) else ServerSocket(0)
        val port get() = socket.localPort

        private val thread = Thread {
            try {
                while (!socket.isClosed) {
                    val client = socket.accept()
                    accepts.incrementAndGet()
                    try {
                        client.soTimeout = 3000
                        when {
                            silent -> Thread.sleep(2500)
                            client is SSLSocket -> {
                                client.startHandshake()
                                requestedNames += (client.session as ExtendedSSLSession).requestedServerNames.size
                                // After the handshake the client must send nothing: only its close may arrive.
                                bytesAfterHandshake += client.getInputStream().read()
                            }
                            else -> client.getOutputStream().apply { write("HTTP/1.1 200 OK\r\n\r\n".toByteArray()); flush() }
                        }
                    } catch (_: Exception) {
                    } finally {
                        client.close()
                    }
                }
            } catch (_: Exception) {
            }
        }.apply { isDaemon = true; start() }

        override fun close() {
            socket.close()
            thread.interrupt()
        }

        private fun tlsServerSocket(name: String): ServerSocket {
            val store = KeyStore.getInstance("PKCS12")
            javaClass.getResourceAsStream("/gateway-probe/$name").use { store.load(it, "changeit".toCharArray()) }
            val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, "changeit".toCharArray()) }
            val ctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
            return ctx.serverSocketFactory.createServerSocket(0, 5, InetAddress.getLoopbackAddress()) as SSLServerSocket
        }
    }

    private fun server(keystore: String?, silent: Boolean = false) = Server(keystore, silent).also { servers += it }

    private class Locator(var endpoint: GatewayEndpoint?) : GatewayLocator {
        override fun locate() = endpoint
    }

    private var now = 1_000_000L

    private fun probe(server: Server, networkId: Long = 1L, allow: (InetAddress) -> Boolean = { true }): Pair<GatewayIdentityProbeImpl, Locator> {
        val locator = Locator(GatewayEndpoint(InetAddress.getLoopbackAddress(), networkId, SocketFactory.getDefault()))
        return GatewayIdentityProbeImpl(locator, { now }, server.port, allow) to locator
    }

    private fun leafOf(keystore: String): X509Certificate {
        val store = KeyStore.getInstance("PKCS12")
        javaClass.getResourceAsStream("/gateway-probe/$keystore").use { store.load(it, "changeit".toCharArray()) }
        return store.getCertificate("gw") as X509Certificate
    }

    @Test
    fun `a self-signed gateway gives a proven key built from its certificate`() = runTest {
        val s = server("selfsigned.p12")
        val key = probe(s).first.probe()!!
        val leaf = leafOf("selfsigned.p12")
        val expected = MessageDigest.getInstance("SHA-256").run {
            update("netlens-gateway-tls-v1\u0000".toByteArray(Charsets.US_ASCII))
            update(leaf.publicKey.encoded)
            update(0)
            update(leaf.serialNumber.toByteArray())
            update(0)
            update(leaf.notBefore.time.toString().toByteArray(Charsets.US_ASCII))
            digest().joinToString("") { "%02x".format(it) }
        }
        assertEquals("gw-id:tls_key_sha256:$expected", key.key)
        // the plain public-key hash would be a different (and weaker) identity: this one also binds serial and issue date
        val plain = MessageDigest.getInstance("SHA-256").digest(leaf.publicKey.encoded).joinToString("") { "%02x".format(it) }
        assertNotEquals(plain, expected)
        assertEquals(key, NetworkKey.parse(key.key))
    }

    @Test
    fun `the same router gives the same key and another router another`() = runTest {
        val a = probe(server("selfsigned.p12")).first.probe()
        val again = probe(server("selfsigned.p12")).first.probe()
        val other = probe(server("selfsigned2.p12")).first.probe()
        assertEquals(a, again)
        assertNotEquals(a, other)
        assertTrue(other != null)
    }

    @Test
    fun `the handshake sends no server name and nothing after it`() = runTest {
        val s = server("selfsigned.p12")
        probe(s).first.probe()
        repeat(40) { if (s.bytesAfterHandshake.isEmpty()) Thread.sleep(50) }
        assertEquals(listOf(0), s.requestedNames.toList())
        assertEquals(listOf(-1), s.bytesAfterHandshake.toList())
    }

    @Test
    fun `a certificate signed by a CA is refused`() = runTest {
        assertNull(probe(server("caissued.p12")).first.probe())
    }

    @Test
    fun `a certificate whose issuer equals its subject but is not signed by its own key is refused`() = runTest {
        assertNull(probe(server("forged.p12")).first.probe())
    }

    @Test
    fun `a server that does not speak TLS, answers nothing, or is not there gives nothing`() = runTest {
        assertNull(probe(server(null)).first.probe())
        assertNull(probe(server("selfsigned.p12", silent = true)).first.probe())
        val gone = server("selfsigned.p12").also { it.close() }
        assertNull(probe(gone).first.probe())
    }

    @Test
    fun `only a private IPv4 gateway is a target`() {
        fun ok(ip: String) = isProbeTarget(InetAddress.getByName(ip))
        listOf("192.168.1.1", "10.0.0.1", "172.16.0.1", "172.31.255.254").forEach { assertTrue(ok(it), it) }
        listOf("8.8.8.8", "172.15.0.1", "172.32.0.1", "127.0.0.1", "0.0.0.0", "169.254.1.1", "100.64.0.1", "224.0.0.1", "::1", "fd00::1", "fe80::1", "2001:4860:4860::8888")
            .forEach { assertFalse(ok(it), it) }
    }

    @Test
    fun `with the real target rule a loopback gateway is never contacted`() = runTest {
        val s = server("selfsigned.p12")
        val (p, _) = probe(s, allow = ::isProbeTarget)
        assertNull(p.probe())
        assertEquals(0, s.accepts.get())
    }

    @Test
    fun `no gateway gives nothing`() = runTest {
        val (p, locator) = probe(server("selfsigned.p12"))
        locator.endpoint = null
        assertNull(p.probe())
    }

    @Test
    fun `a good answer is remembered for ten minutes and then asked again`() = runTest {
        val s = server("selfsigned.p12")
        val (p, _) = probe(s)
        val first = p.probe()
        now += 9 * 60_000
        assertEquals(first, p.probe())
        assertEquals(1, s.accepts.get())
        now += 2 * 60_000
        assertEquals(first, p.probe())
        assertEquals(2, s.accepts.get())
    }

    @Test
    fun `a failure is remembered for a minute and then asked again`() = runTest {
        val s = server("caissued.p12")
        val (p, _) = probe(s)
        assertNull(p.probe())
        now += 30_000
        assertNull(p.probe())
        assertEquals(1, s.accepts.get())
        now += 40_000
        assertNull(p.probe())
        assertEquals(2, s.accepts.get())
    }

    @Test
    fun `an answer learned on one network is not served on another`() = runTest {
        val s = server("selfsigned.p12")
        val (p, locator) = probe(s, networkId = 1)
        p.probe()
        locator.endpoint = GatewayEndpoint(InetAddress.getLoopbackAddress(), 2L, SocketFactory.getDefault())
        p.probe()
        assertEquals(2, s.accepts.get())
    }
}
