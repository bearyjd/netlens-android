package com.ventouxlabs.netlens.feature.ping.model

data class PingResult(
    val sequenceNumber: Int,
    val latencyMs: Float? = null,
    val isTimeout: Boolean = false,
    val ttl: Int? = null,
    val ip: String? = null,
    /** How a timeout is known. Says nothing about a reply. */
    val evidence: TimeoutEvidence = TimeoutEvidence.REPORTED,
    /** Which stretch of sampling this belongs to. A pause ends one, and ping numbers anew after it. */
    val segment: Int = 0,
)

enum class TimeoutEvidence {
    /** `ping` printed a line saying this packet failed. */
    REPORTED,

    /** `ping` printed nothing for it, but did for a later sequence number. */
    SEQUENCE_GAP,

    /** Only the lack of output: nothing shows the packet was sent. */
    SILENCE,
}
