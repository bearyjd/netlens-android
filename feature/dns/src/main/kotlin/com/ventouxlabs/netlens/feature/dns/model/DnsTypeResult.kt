package com.ventouxlabs.netlens.feature.dns.model

/** One resource record. Every string is already flattened and safe to show or export. */
data class DnsRecord(
    val typeLabel: String,
    val name: String,
    val value: String,
    val ttl: Long,
)

/** What one query for one record type produced. */
sealed interface DnsTypeResult {
    val type: DnsRecordType
    val server: String
    val elapsedMs: Long

    /** The server replied, with any response code. */
    data class Response(
        override val type: DnsRecordType,
        override val server: String,
        override val elapsedMs: Long,
        val rcode: String,
        val flags: List<String> = emptyList(),
        val answers: List<DnsRecord> = emptyList(),
        val authority: List<DnsRecord> = emptyList(),
        val omittedAnswers: Int = 0,
        val omittedAuthority: Int = 0,
    ) : DnsTypeResult {
        /** True when the server answered the question, including "there is nothing there". */
        val isAnswered: Boolean get() = rcode == "NOERROR" || rcode == "NXDOMAIN"

        /** Answer records of the type asked for, without the CNAMEs and others that came along. */
        val requestedRecords: List<DnsRecord> get() = answers.filter { it.typeLabel == type.displayName }
    }

    /** No usable reply: a timeout or a socket error. */
    data class TransportError(
        override val type: DnsRecordType,
        override val server: String,
        override val elapsedMs: Long,
        val message: String?,
    ) : DnsTypeResult
}
