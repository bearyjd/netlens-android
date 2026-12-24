package com.ventouxlabs.netlens.feature.dns.engine

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.content.ByteArrayContent
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import org.xbill.DNS.Flags
import org.xbill.DNS.Message
import org.xbill.DNS.Rcode
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Sends one DNS query over HTTPS (RFC 8484, POST).
 *
 * OkHttp, not the CIO engine used elsewhere: CIO has no HTTP/2, which the RFC recommends and some
 * servers require. Redirects are not followed, so a query only ever goes to the server the user chose.
 *
 * No exception message may quote the URL: its path can hold a private account ID, and the message is
 * shown and exported. Ktor's own timeout messages do quote it, so they are replaced here.
 */
internal class DohClient(engine: HttpClientEngine = okHttpEngine()) {

    private val client = HttpClient(engine) {
        followRedirects = false
        expectSuccess = false
    }

    suspend fun send(url: String, query: Message): Message {
        // RFC 8484 4.1: ID 0. HTTP already pairs the reply with its query.
        query.header.id = 0
        val reply = try {
            withTimeoutOrNull(TIMEOUT_MS) { post(url, query.toWire()) }
        } catch (_: ConnectTimeoutException) {
            null
        } catch (_: SocketTimeoutException) {
            null
        } ?: throw SocketTimeoutException("Timed out")

        val response = Message(reply)
        val question = response.question
        val matches = if (question == null) response.rcode != Rcode.NOERROR else question == query.question
        if (!response.header.getFlag(Flags.QR.toInt()) || !matches) {
            throw IOException("The reply does not match the query")
        }
        return response
    }

    private suspend fun post(url: String, body: ByteArray): ByteArray =
        client.preparePost(url) {
            header(HttpHeaders.Accept, DNS_MESSAGE.toString())
            setBody(ByteArrayContent(body, DNS_MESSAGE))
        }.execute { response ->
            if (response.status.value != HTTP_OK) throw IOException("The server returned HTTP ${response.status.value}")
            // Not contentType(): it throws a non-IOException on a malformed header.
            val type = response.headers[HttpHeaders.ContentType].orEmpty().substringBefore(';').trim()
            if (!type.equals(DNS_MESSAGE.toString(), ignoreCase = true)) {
                throw IOException("The server did not send a DNS-over-HTTPS reply")
            }
            val bytes = response.bodyAsChannel().readRemaining(MAX_MESSAGE_BYTES + 1L).readByteArray()
            if (bytes.size > MAX_MESSAGE_BYTES) throw IOException("The reply is too large")
            bytes
        }

    companion object {
        private val DNS_MESSAGE = ContentType("application", "dns-message")
        private const val HTTP_OK = 200
        private const val TIMEOUT_MS = 10_000L

        // Shorter than the whole query, so a dead first address leaves time for the next one.
        private const val CONNECT_TIMEOUT_MS = 4_000L
        internal const val MAX_MESSAGE_BYTES = 65_535

        /** What to show for [url]: scheme, host and port. The path can hold a private account ID. */
        fun displayName(url: String): String = URI(url).let { uri ->
            "https://${uri.host}" + if (uri.port == -1) "" else ":${uri.port}"
        }

        private fun okHttpEngine(): HttpClientEngine = OkHttp.create {
            config { connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS) }
        }
    }
}
