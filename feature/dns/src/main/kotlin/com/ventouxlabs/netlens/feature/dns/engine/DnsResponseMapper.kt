package com.ventouxlabs.netlens.feature.dns.engine

import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.feature.dns.model.DnsRecord
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import org.xbill.DNS.AAAARecord
import org.xbill.DNS.ARecord
import org.xbill.DNS.CNAMERecord
import org.xbill.DNS.Flags
import org.xbill.DNS.MXRecord
import org.xbill.DNS.Message
import org.xbill.DNS.NSRecord
import org.xbill.DNS.PTRRecord
import org.xbill.DNS.Rcode
import org.xbill.DNS.Record
import org.xbill.DNS.SOARecord
import org.xbill.DNS.SRVRecord
import org.xbill.DNS.Section
import org.xbill.DNS.TXTRecord
import org.xbill.DNS.Type
import java.net.SocketTimeoutException
import java.util.concurrent.TimeoutException

/**
 * Turns a dnsjava reply into the model. Pure: no I/O. The reply is hostile input, so every string
 * taken from it is flattened here and each section is capped.
 */
internal object DnsResponseMapper {

    const val MAX_RECORDS_PER_SECTION = 100
    private const val MAX_CAUSE_DEPTH = 8

    // AD and CD are left out on purpose: NetLens does no DNSSEC validation and must not imply it.
    private val REPORTED_FLAGS = listOf(
        Flags.AA.toInt() to "aa",
        Flags.TC.toInt() to "tc",
        Flags.RD.toInt() to "rd",
        Flags.RA.toInt() to "ra",
    )

    fun map(type: DnsRecordType, server: String, elapsedMs: Long, response: Message): DnsTypeResult.Response {
        val answers = response.getSection(Section.ANSWER)
        val authority = response.getSection(Section.AUTHORITY)
        return DnsTypeResult.Response(
            type = type,
            server = clean(server),
            elapsedMs = elapsedMs,
            rcode = clean(Rcode.string(response.rcode)),
            flags = REPORTED_FLAGS.filter { (bit, _) -> response.header.getFlag(bit) }.map { it.second },
            answers = answers.take(MAX_RECORDS_PER_SECTION).map(::mapRecord),
            authority = authority.take(MAX_RECORDS_PER_SECTION).map(::mapRecord),
            omittedAnswers = (answers.size - MAX_RECORDS_PER_SECTION).coerceAtLeast(0),
            omittedAuthority = (authority.size - MAX_RECORDS_PER_SECTION).coerceAtLeast(0),
            requestedValues = answers.filter { it.type == type.dnsType }.map { clean(valueOf(it)) },
        )
    }

    fun transportError(type: DnsRecordType, server: String, elapsedMs: Long, cause: Exception) =
        DnsTypeResult.TransportError(
            type = type,
            server = clean(server),
            elapsedMs = elapsedMs,
            message = DisplayText.flatten(cause.message),
            timedOut = isTimeout(cause),
        )

    // dnsjava reports a timeout either directly or wrapped in an IOException.
    private fun isTimeout(cause: Throwable): Boolean =
        generateSequence(cause) { it.cause }
            .take(MAX_CAUSE_DEPTH)
            .any { it is SocketTimeoutException || it is TimeoutException }

    private fun mapRecord(record: Record) = DnsRecord(
        typeLabel = clean(Type.string(record.type)),
        name = clean(record.name.toString()),
        value = clean(valueOf(record)),
        ttl = record.ttl,
    )

    private fun valueOf(record: Record): String = when (record) {
        is ARecord -> record.address.hostAddress.orEmpty()
        is AAAARecord -> record.address.hostAddress.orEmpty()
        is MXRecord -> "${record.priority} ${record.target}"
        is TXTRecord -> record.strings.joinToString(" ")
        is CNAMERecord -> record.target.toString()
        is NSRecord -> record.target.toString()
        is SOARecord -> "${record.host} ${record.admin} ${record.serial} ${record.refresh} " +
            "${record.retry} ${record.expire} ${record.minimum}"
        is PTRRecord -> record.target.toString()
        is SRVRecord -> "${record.priority} ${record.weight} ${record.port} ${record.target}"
        else -> record.rdataToString()
    }

    private fun clean(value: String): String = DisplayText.flatten(value).orEmpty()
}
