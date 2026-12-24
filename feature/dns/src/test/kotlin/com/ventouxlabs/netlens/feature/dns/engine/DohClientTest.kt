package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.core.network.testing.SsrfRedirectProbe
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.xbill.DNS.ARecord
import org.xbill.DNS.DClass
import org.xbill.DNS.Flags
import org.xbill.DNS.Message
import org.xbill.DNS.Name
import org.xbill.DNS.Rcode
import org.xbill.DNS.Record
import org.xbill.DNS.Section
import org.xbill.DNS.Type
import java.net.InetAddress
import java.net.SocketTimeoutException

class DohClientTest {

    private val url = "https://dns.example:8443/secret-id?key=hidden"

    private fun query() = Message.newQuery(Record.newRecord(Name.fromString("example.com."), Type.A, DClass.IN))

    private fun answer(query: Message, edit: Message.() -> Unit = {}): ByteArray = Message(query.header.id).apply {
        header.setFlag(Flags.QR.toInt())
        addRecord(query.question, Section.QUESTION)
        addRecord(ARecord(query.question.name, DClass.IN, 60, InetAddress.getByName("192.0.2.1")), Section.ANSWER)
        edit()
    }.toWire()

    private fun replying(
        type: String? = "application/dns-message",
        status: HttpStatusCode = HttpStatusCode.OK,
        body: (Message) -> ByteArray = { answer(it) },
    ) = MockEngine { request ->
        val headers = if (type == null) headersOf() else headersOf(HttpHeaders.ContentType, type)
        respond(body(Message(request.body.toByteArray())), status, headers)
    }

    private suspend fun lookup(engine: MockEngine) = DnsResolverImpl(
        send = { _, _ -> error("plain DNS must not be used") },
        dohClient = { DohClient(engine) },
        resolverOverride = { url },
    ).lookup("example.com", setOf(DnsRecordType.A)).getOrThrow().single()

    private suspend fun failure(engine: MockEngine): DnsTypeResult.TransportError {
        val result = lookup(engine) as DnsTypeResult.TransportError
        assertFalse("secret-id" in result.message.orEmpty() || "hidden" in result.message.orEmpty())
        assertEquals("https://dns.example:8443", result.server)
        return result
    }

    @Test
    fun `a lookup posts one DNS message and shows the host only`() = runTest {
        val engine = replying()
        val result = lookup(engine) as DnsTypeResult.Response

        assertEquals(listOf("192.0.2.1"), result.requestedValues)
        assertEquals("https://dns.example:8443", result.server)
        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals(url, request.url.toString())
        assertEquals("application/dns-message", request.headers[HttpHeaders.Accept])
        assertEquals("application/dns-message", request.body.contentType.toString())
        assertEquals(0, Message(request.body.toByteArray()).header.id)
    }

    @Test
    fun `NXDOMAIN is a reply and an error code may omit the question`() = runTest {
        val missing = lookup(replying { q -> answer(q) { header.rcode = Rcode.NXDOMAIN } })
        assertEquals("NXDOMAIN", (missing as DnsTypeResult.Response).rcode)

        val refused = lookup(
            replying {
                Message(0).apply {
                    header.setFlag(Flags.QR.toInt())
                    header.rcode = Rcode.REFUSED
                }.toWire()
            },
        )
        assertEquals("REFUSED", (refused as DnsTypeResult.Response).rcode)
    }

    @Test
    fun `a redirect is refused and not followed`() = runTest {
        val probe = SsrfRedirectProbe()
        assertEquals("The server returned HTTP 302", failure(probe.engine).message)
        probe.assertPrivateHostNotContacted()
    }

    @Test
    fun `replies that are not a matching DNS message are failures`() = runTest {
        failure(replying(status = HttpStatusCode.NotFound))
        failure(replying(type = "text/html") { "<html>".toByteArray() })
        failure(replying(type = null))
        failure(replying(type = "bad header"))
        failure(replying { byteArrayOf(1, 2, 3) })
        failure(replying { ByteArray(0) })
        failure(replying { it.toWire() }) // the query echoed back
        val other = Record.newRecord(Name.fromString("other.example."), Type.A, DClass.IN)
        failure(replying { answer(Message.newQuery(other)) })
        assertEquals("The reply is too large", failure(replying { ByteArray(DohClient.MAX_MESSAGE_BYTES + 1) }).message)
    }

    @Test
    fun `a media type parameter is accepted`() = runTest {
        assertTrue(lookup(replying(type = "Application/DNS-Message; charset=utf-8")) is DnsTypeResult.Response)
    }

    @Test
    fun `a server that never answers times out`() = runTest {
        val silent = MockEngine { awaitCancellation() }
        val error = runCatching { DohClient(silent).send(url, query()) }.exceptionOrNull()
        assertTrue(error is SocketTimeoutException)
        assertEquals("Timed out", error!!.message)
    }

    @Test
    fun `a timeout that quotes the address is replaced`() = runTest {
        val result = failure(MockEngine { throw SocketTimeoutException("timeout [url=$url]") })
        assertTrue(result.timedOut)
        assertEquals("Timed out", result.message)
    }

    @Test
    fun `cancelling a lookup ends it without a result`() = runTest {
        val asked = CompletableDeferred<Unit>()
        val silent = MockEngine {
            asked.complete(Unit)
            awaitCancellation()
        }
        var finished = false
        val job = launch {
            lookup(silent)
            finished = true
        }
        asked.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertFalse(finished)
    }
}
