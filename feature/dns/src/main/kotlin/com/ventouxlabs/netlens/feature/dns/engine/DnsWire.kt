package com.ventouxlabs.netlens.feature.dns.engine

import org.xbill.DNS.Flags
import org.xbill.DNS.Message
import org.xbill.DNS.Rcode
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream

/** What the encrypted transports share: framing, and the check that a reply belongs to its query. */
internal object DnsWire {

    private const val BITS_PER_BYTE = 8

    /** Parses [reply] and refuses anything that is not an answer to [query]. */
    fun parseReply(reply: ByteArray, query: Message): Message {
        val response = Message(reply)
        val question = response.question
        val matches = if (question == null) response.rcode != Rcode.NOERROR else question == query.question
        if (!response.header.getFlag(Flags.QR.toInt()) || response.header.id != query.header.id || !matches) {
            throw IOException("The reply does not match the query")
        }
        return response
    }

    /** The two-byte length that comes before a message on a stream (RFC 1035 4.2.2), then the message. */
    fun framed(message: ByteArray): ByteArray =
        byteArrayOf((message.size shr BITS_PER_BYTE).toByte(), message.size.toByte()) + message

    /** Reads one framed message. The length field caps it at 65,535 bytes. */
    fun readFramed(input: InputStream): ByteArray = DataInputStream(input).run {
        ByteArray(readUnsignedShort()).also(::readFully)
    }
}
