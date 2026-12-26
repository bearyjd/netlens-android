package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.xbill.DNS.ARecord
import org.xbill.DNS.DClass
import org.xbill.DNS.Flags
import org.xbill.DNS.Message
import org.xbill.DNS.Name
import org.xbill.DNS.Record
import org.xbill.DNS.Section
import org.xbill.DNS.Type
import tech.kwik.core.QuicConnection
import tech.kwik.core.QuicStream
import tech.kwik.core.log.NullLogger
import tech.kwik.core.server.ApplicationProtocolConnection
import tech.kwik.core.server.ApplicationProtocolConnectionFactory
import tech.kwik.core.server.ServerConnectionConfig
import tech.kwik.core.server.ServerConnector
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.KeyStore
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Real QUIC against a server on this machine, so the certificate checks are the real ones. */
class DoqClientTest {

    private val certificate = HeldCertificate.Builder().commonName("localhost").addSubjectAlternativeName("localhost").build()
    private val elsewhere = HeldCertificate.Builder().commonName("other.example").addSubjectAlternativeName("other.example").build()
    private val queries = CopyOnWriteArrayList<Message>()
    private var server: ServerConnector? = null
    private var socket: DatagramSocket? = null

    @AfterEach
    fun stop() {
        server?.close()
        socket?.close()
    }

    private fun serve(held: HeldCertificate = certificate, protocol: String = "doq", handle: (QuicStream) -> Unit): Int {
        val keys = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("k", held.keyPair.private, "pw".toCharArray(), arrayOf(held.certificate))
        }
        val udp = DatagramSocket(0, InetAddress.getByName("localhost")).also { socket = it }
        server = ServerConnector.builder()
            .withLogger(NullLogger())
            .withSocket(udp)
            .withKeyStore(keys, "k", "pw".toCharArray())
            .withConfiguration(ServerConnectionConfig.builder().maxOpenPeerInitiatedBidirectionalStreams(10).build())
            .build().apply {
                registerApplicationProtocol(
                    protocol,
                    object : ApplicationProtocolConnectionFactory {
                        override fun createConnection(protocol: String, connection: QuicConnection) =
                            object : ApplicationProtocolConnection {
                                override fun acceptPeerInitiatedStream(stream: QuicStream) {
                                    thread(isDaemon = true) { runCatching { handle(stream) } }
                                }
                            }
                    },
                )
                start()
            }
        return udp.localPort
    }

    private fun replying(held: HeldCertificate = certificate, body: (Message) -> ByteArray = { answer(it) }) = serve(held) { stream ->
        // readBytes returns only when the client has ended its side, as RFC 9250 requires.
        val sent = stream.inputStream.readBytes()
        val query = Message(DnsWire.readFramed(sent.inputStream()))
        queries += query
        stream.outputStream.use { it.write(DnsWire.framed(body(query))) }
    }

    private fun answer(query: Message, edit: Message.() -> Unit = {}): ByteArray = Message(query.header.id).apply {
        header.setFlag(Flags.QR.toInt())
        addRecord(query.question, Section.QUESTION)
        addRecord(ARecord(query.question.name, DClass.IN, 60, InetAddress.getByName("192.0.2.1")), Section.ANSWER)
        edit()
    }.toWire()

    private fun client(trusted: HeldCertificate = certificate, timeoutMs: Long = 5_000) = DoqClient(
        HandshakeCertificates.Builder().addTrustedCertificate(trusted.certificate).build().trustManager,
        timeoutMs,
    )

    private fun lookup(port: Int, client: DoqClient = client()): DnsTypeResult = runBlocking {
        DnsResolverImpl(
            send = { _, _ -> error("plain DNS must not be used") },
            doqClient = { client },
            resolverOverride = { "quic://localhost:$port" },
        ).lookup("example.com", setOf(DnsRecordType.A)).getOrThrow().single()
    }

    private fun failure(port: Int, client: DoqClient = client()) = lookup(port, client) as DnsTypeResult.TransportError

    @Test
    fun `a lookup sends one framed query with ID 0 and shows the server`() {
        val port = replying()
        val result = lookup(port) as DnsTypeResult.Response

        assertEquals(listOf("192.0.2.1"), result.requestedValues)
        assertEquals("quic://localhost:$port", result.server)
        assertEquals("example.com.", queries.single().question.name.toString())
        assertEquals(0, queries.single().header.id)
    }

    @Test
    fun `a certificate for another host is refused before the query is sent`() {
        val result = failure(replying(elsewhere), client(trusted = elsewhere))
        assertFalse(result.timedOut)
        assertEquals("servername does not match", result.message)
        assertTrue(queries.isEmpty())
    }

    @Test
    fun `an untrusted certificate is refused before the query is sent`() {
        val result = failure(replying(), client(trusted = elsewhere))
        assertFalse(result.timedOut)
        assertFalse("tech.kwik" in result.message.orEmpty(), result.message)
        assertTrue(queries.isEmpty())
    }

    @Test
    fun `a failure shows the reason without Kwik's class name, also when a release build shortens it`() {
        val shown = mapOf(
            "Handshake error: tech.kwik.agent15.alert.CertificateUnknownAlert: servername does not match" to
                "servername does not match",
            "Handshake error: O6.a: servername does not match" to "servername does not match",
            "Handshake error: Server closed connection: TLS error 80:" to "Server closed connection: TLS error 80",
            "Handshake error: O6.a" to "The QUIC connection failed",
            "Handshake error: " to "The QUIC connection failed",
            null to "The QUIC connection failed",
        )
        shown.forEach { (message, expected) -> assertEquals(expected, quicFailureReason(message)) }
    }

    @Test
    fun `a QUIC server that is not a DNS server is refused`() {
        assertFalse(failure(serve(protocol = "h3") { }).timedOut)
    }

    @Test
    fun `replies that are not a matching DNS message are failures`() {
        val other = Record.newRecord(Name.fromString("other.example."), Type.A, DClass.IN)
        val bad = ArrayDeque<(Message) -> ByteArray>(
            listOf({ ByteArray(0) }, { byteArrayOf(1, 2, 3) }, { it.toWire() }, { answer(Message.newQuery(other)) }),
        )
        val port = replying { bad.removeFirst()(it) }
        repeat(bad.size) { failure(port) }
        assertTrue(bad.isEmpty())
    }

    @Test
    fun `a stream ended early is a failure`() {
        val port = serve { stream ->
            stream.inputStream.readBytes()
            stream.outputStream.use { it.write(byteArrayOf(0, 50, 1, 2)) }
        }
        assertEquals("The server closed the connection without a reply", failure(port).message)
    }

    @Test
    fun `a server that never answers times out`() {
        val silent = DatagramSocket(0, InetAddress.getByName("localhost")).also { socket = it }
        listOf(silent.localPort, serve { Thread.sleep(30_000) }).forEach { port ->
            val result = failure(port, client(timeoutMs = 1_000))
            assertTrue(result.timedOut)
            assertEquals("Timed out", result.message)
        }
        silent.close()
    }

    @Test
    fun `cancelling returns at once and ends the threads`() = runBlocking {
        val port = serve { Thread.sleep(30_000) }
        val query = Message.newQuery(Record.newRecord(Name.fromString("example.com."), Type.A, DClass.IN))
        val job = launch(Dispatchers.IO) { client(timeoutMs = 60_000).send("quic://localhost:$port", query) }
        delay(1_000)
        withTimeout(1_000) { job.cancelAndJoin() }
        withTimeout(10_000) { while (receiverLoops() > 0) delay(50) }
    }

    private fun receiverLoops() = Thread.getAllStackTraces().keys.count { it.name == "receiver-loop" && it.isAlive }
}
