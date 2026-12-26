package com.ventouxlabs.netlens.feature.dns.engine

import kotlinx.coroutines.withTimeoutOrNull
import org.xbill.DNS.Message
import tech.kwik.agent15.TlsConstants.CipherSuite
import tech.kwik.agent15.TlsConstants.NamedGroup
import tech.kwik.agent15.env.PlatformMapping
import tech.kwik.core.QuicClientConnection
import java.io.EOFException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URI
import java.time.Duration
import javax.net.ssl.X509TrustManager

/**
 * Sends one DNS query over QUIC (RFC 9250), using Kwik. The certificate must be trusted and must be
 * for the host the user typed; Kwik checks both during the handshake, before the query is sent.
 */
internal class DoqClient(
    private val trustManager: X509TrustManager? = null,
    private val timeoutMs: Long = TIMEOUT_MS,
) {

    suspend fun send(url: String, query: Message): Message {
        // RFC 9250 4.2.1: ID 0. The stream already pairs the reply with its query.
        query.header.id = 0
        val uri = URI(url)
        val port = if (uri.port == -1) DEFAULT_PORT else uri.port
        val reply = withTimeoutOrNull(timeoutMs) {
            val open = OpenConnection()
            abandonable(onAbandon = open::close) { exchange(open, uri.host, port, query.toWire()) }
        } ?: throw SocketTimeoutException("Timed out")
        return DnsWire.parseReply(reply, query)
    }

    private fun exchange(open: OpenConnection, host: String, port: Int, query: ByteArray): ByteArray = try {
        // Building it looks the host up.
        val connection = connection(host, port)
        try {
            open.set(connection)
            connection.connect()
            val stream = connection.createStream(true)
            // RFC 9250 4.2: one query per stream, and the client then ends its side.
            stream.outputStream.use { it.write(DnsWire.framed(query)) }
            DnsWire.readFramed(stream.inputStream)
        } finally {
            connection.close(DOQ_NO_ERROR, null)
        }
    } catch (_: EOFException) {
        throw IOException("The server closed the connection without a reply")
    } catch (e: IOException) {
        throw IOException(reason(e), e)
    } catch (e: RuntimeException) {
        // Kwik reports some refusals this way, such as a server that allows no streams.
        throw IOException(reason(e), e)
    }

    private fun connection(host: String, port: Int): QuicClientConnection {
        if (System.getProperty("java.vm.name") == "Dalvik") {
            PlatformMapping.usePlatformMapping(PlatformMapping.Platform.Android)
        }
        return QuicClientConnection.newBuilder()
            .host(host)
            .port(port)
            .applicationProtocol("doq")
            // Left to the whole-query timeout, so that there is one limit and one message.
            .connectTimeout(Duration.ofMillis(timeoutMs * 2))
            .maxIdleTimeout(Duration.ofMillis(timeoutMs * 2))
            .maxOpenPeerInitiatedBidirectionalStreams(0)
            .maxOpenPeerInitiatedUnidirectionalStreams(0)
            // Only what every supported Android version has: Kwik's X25519 and ChaCha20 need newer ones.
            // TLS 1.3 makes the first of each mandatory, so every server can use them.
            .supportedGroups(listOf(NamedGroup.secp256r1, NamedGroup.secp384r1, NamedGroup.secp521r1))
            .cipherSuite(CipherSuite.TLS_AES_128_GCM_SHA256)
            .cipherSuite(CipherSuite.TLS_AES_256_GCM_SHA384)
            .apply { trustManager?.let(::customTrustManager) }
            .build()
    }

    /** Kwik puts its class name before the reason, as in "Handshake error: tech.kwik...Alert: reason". */
    private fun reason(e: Exception): String =
        e.message?.substringAfterLast("Alert: ")?.ifBlank { null } ?: "The QUIC connection failed"

    /** The connection in use, so that a cancelled query can close it and unblock its thread. */
    private class OpenConnection {
        private var closed = false
        private var connection: QuicClientConnection? = null

        @Synchronized
        fun set(next: QuicClientConnection) {
            if (closed) throw IOException("Cancelled")
            connection = next
        }

        fun close() {
            val open = synchronized(this) {
                closed = true
                connection
            }
            open?.close(DOQ_NO_ERROR, null)
        }
    }

    private companion object {
        const val DEFAULT_PORT = 853
        const val TIMEOUT_MS = 10_000L
        const val DOQ_NO_ERROR = 0L
    }
}
