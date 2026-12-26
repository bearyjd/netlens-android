package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Real TLS against a server on the loopback address, so the certificate checks are the real ones. */
class DotClientTest {

    private val loopback = InetAddress.getLoopbackAddress()
    private val certificate = HeldCertificate.Builder().addSubjectAlternativeName("dns.example").build()
    private val trusting = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
    private val queries = CopyOnWriteArrayList<Message>()
    private var server: ServerSocket? = null

    @AfterEach
    fun stop() {
        server?.close()
    }

    private fun serve(tls: Boolean = true, handle: (Socket) -> Unit): Int {
        val socket = if (tls) {
            HandshakeCertificates.Builder().heldCertificate(certificate).build()
                .sslContext().serverSocketFactory.createServerSocket(0, 50, loopback)
        } else {
            ServerSocket(0, 50, loopback)
        }
        server = socket
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { client.use(handle) } }
            }
        }
        return socket.localPort
    }

    private fun replying(body: (Message) -> ByteArray = { answer(it) }): Int = serve { client ->
        val input = DataInputStream(client.getInputStream())
        val query = Message(ByteArray(input.readUnsignedShort()).also(input::readFully))
        queries += query
        client.getOutputStream().apply {
            write(DnsWire.framed(body(query)))
            flush()
        }
    }

    private fun answer(query: Message, edit: Message.() -> Unit = {}): ByteArray = Message(query.header.id).apply {
        header.setFlag(Flags.QR.toInt())
        addRecord(query.question, Section.QUESTION)
        addRecord(ARecord(query.question.name, DClass.IN, 60, InetAddress.getByName("192.0.2.1")), Section.ANSWER)
        edit()
    }.toWire()

    private fun client(
        trust: HandshakeCertificates = trusting,
        timeoutMs: Long = 5_000,
        addresses: List<InetAddress> = listOf(loopback),
    ) = DotClient(trust.sslSocketFactory(), timeoutMs) { addresses }

    private fun lookup(port: Int, client: DotClient = client(), host: String = "dns.example"): DnsTypeResult = runBlocking {
        DnsResolverImpl(
            send = { _, _ -> error("plain DNS must not be used") },
            dotClient = { client },
            resolverOverride = { "tls://$host:$port" },
        ).lookup("example.com", setOf(DnsRecordType.A)).getOrThrow().single()
    }

    private fun failure(port: Int, client: DotClient = client(), host: String = "dns.example") =
        lookup(port, client, host) as DnsTypeResult.TransportError

    @Test
    fun `a lookup sends one framed query and shows the server`() {
        val port = replying()
        val result = lookup(port) as DnsTypeResult.Response

        assertEquals(listOf("192.0.2.1"), result.requestedValues)
        assertEquals("tls://dns.example:$port", result.server)
        assertEquals("example.com.", queries.single().question.name.toString())
    }

    @Test
    fun `a certificate for another host is refused before the query is sent`() {
        val result = failure(replying(), host = "other.example")
        assertFalse(result.timedOut)
        assertTrue(queries.isEmpty())
    }

    @Test
    fun `an untrusted certificate is refused before the query is sent`() {
        val trustsNothing = HandshakeCertificates.Builder()
            .addTrustedCertificate(HeldCertificate.Builder().build().certificate).build()
        val result = failure(replying(), client(trustsNothing))
        assertFalse(result.timedOut)
        assertTrue(queries.isEmpty())
    }

    @Test
    fun `a server without TLS is refused and never sees the query`() {
        val received = CopyOnWriteArrayList<ByteArray>()
        val port = serve(tls = false) { client ->
            received += ByteArray(512).let { it.copyOf(client.getInputStream().read(it)) }
            client.getOutputStream().write("220 hello\r\n".toByteArray())
        }
        failure(port)
        assertFalse(received.any { "example" in String(it, Charsets.ISO_8859_1).replace("dns.example", "") })
    }

    @Test
    fun `replies that are not a matching DNS message are failures`() {
        val other = Record.newRecord(Name.fromString("other.example."), Type.A, DClass.IN)
        val bad = listOf<(Message) -> ByteArray>(
            { ByteArray(0) },
            { byteArrayOf(1, 2, 3) },
            { it.toWire() },
            { answer(it) { header.id = (header.id + 1) and 0xFFFF } },
            { q -> answer(Message.newQuery(other).apply { header.id = q.header.id }) },
        )
        bad.forEach { body ->
            failure(replying(body))
            stop()
        }
    }

    @Test
    fun `a connection closed early is a failure`() {
        assertEquals("The server closed the connection without a reply", failure(serve { it.getInputStream().read() }).message)
        stop()
        val cutShort = serve { client ->
            client.getInputStream().read()
            client.getOutputStream().write(byteArrayOf(0, 50, 1, 2))
        }
        assertEquals("The server closed the connection without a reply", failure(cutShort).message)
    }

    @Test
    fun `a server that never answers times out`() {
        val result = failure(serve { TimeUnit.SECONDS.sleep(30) }, client(timeoutMs = 700))
        assertTrue(result.timedOut)
        assertEquals("Timed out", result.message)
    }

    @Test
    fun `the next address is tried when the first refuses`() {
        val port = replying()
        val refusing = InetAddress.getByName("127.0.0.2")
        assertTrue(lookup(port, client(addresses = listOf(refusing, loopback))) is DnsTypeResult.Response)
    }

    @Test
    fun `cancelling closes the connection`() = runBlocking {
        val asked = CompletableDeferred<Unit>()
        val closed = CompletableDeferred<Unit>()
        val port = serve { client ->
            val input = client.getInputStream()
            input.read()
            asked.complete(Unit)
            // Ends when the client goes away: end of stream, or an error.
            runCatching { while (input.read() != -1) Unit }
            closed.complete(Unit)
        }
        val job = launch(Dispatchers.IO) {
            client(timeoutMs = 60_000).send(
                "tls://dns.example:$port",
                Message.newQuery(Record.newRecord(Name.fromString("example.com."), Type.A, DClass.IN)),
            )
        }
        asked.await()
        job.cancelAndJoin()
        kotlinx.coroutines.withTimeout(5_000) { closed.await() }
    }
}
