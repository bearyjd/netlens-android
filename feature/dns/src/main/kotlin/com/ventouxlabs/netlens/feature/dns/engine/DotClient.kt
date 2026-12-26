package com.ventouxlabs.netlens.feature.dns.engine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.xbill.DNS.Message
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Sends one DNS query over TLS (RFC 7858). The certificate must be trusted and must be for the host
 * the user typed; there is no fallback to an unverified or plain connection.
 */
internal class DotClient(
    private val sslSocketFactory: SSLSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory,
    private val timeoutMs: Long = TIMEOUT_MS,
    private val resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
) {

    suspend fun send(url: String, query: Message): Message {
        val uri = URI(url)
        val host = uri.host.removeSurrounding("[", "]")
        val port = if (uri.port == -1) DEFAULT_PORT else uri.port
        val reply = try {
            withTimeoutOrNull(timeoutMs) {
                val open = OpenSocket()
                abandonable(onAbandon = open::close) { exchange(open, host, port, query.toWire()) }
            }
        } catch (_: SocketTimeoutException) {
            null
        } catch (_: EOFException) {
            throw IOException("The server closed the connection without a reply")
        } ?: throw SocketTimeoutException("Timed out")
        return DnsWire.parseReply(reply, query)
    }

    private fun exchange(open: OpenSocket, host: String, port: Int, query: ByteArray): ByteArray {
        val plain = connect(open, host, port)
        return plain.use {
            val tls = sslSocketFactory.createSocket(plain, host, port, true) as SSLSocket
            tls.use {
                // Without this a socket checks the chain but not that the certificate is for this host.
                tls.sslParameters = tls.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                tls.startHandshake()
                tls.outputStream.apply {
                    write(DnsWire.framed(query))
                    flush()
                }
                DnsWire.readFramed(tls.inputStream)
            }
        }
    }

    private fun connect(open: OpenSocket, host: String, port: Int): Socket {
        var failure: IOException? = null
        for (address in resolve(host)) {
            val socket = Socket()
            try {
                open.set(socket)
                socket.soTimeout = timeoutMs.toInt()
                socket.connect(InetSocketAddress(address, port), CONNECT_TIMEOUT_MS)
                return socket
            } catch (e: IOException) {
                socket.close()
                failure = e
            }
        }
        throw failure ?: IOException("The server has no address")
    }

    /** The socket in use, so that a cancelled query can close it and unblock its thread. */
    private class OpenSocket {
        private var closed = false
        private var socket: Socket? = null

        @Synchronized
        fun set(next: Socket) {
            if (closed) {
                next.close()
                throw IOException("Cancelled")
            }
            socket = next
        }

        @Synchronized
        fun close() {
            closed = true
            socket?.close()
        }
    }

    companion object {
        private const val DEFAULT_PORT = 853
        private const val TIMEOUT_MS = 10_000L

        // Shorter than the whole query, so a dead first address leaves time for the next one.
        private const val CONNECT_TIMEOUT_MS = 4_000
    }
}

/**
 * Runs blocking [block] so that a caller that is cancelled or times out returns at once, even while a
 * thread is stuck in a name lookup. [onAbandon] then closes what the block has open.
 */
internal suspend fun <T> abandonable(onAbandon: () -> Unit, block: () -> T): T {
    val scope = CoroutineScope(Dispatchers.IO)
    val work = scope.async { block() }
    try {
        return work.await()
    } finally {
        if (!work.isCompleted) {
            scope.launch { onAbandon() }
            work.cancel()
        }
    }
}
