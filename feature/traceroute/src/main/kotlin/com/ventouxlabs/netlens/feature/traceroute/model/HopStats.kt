package com.ventouxlabs.netlens.feature.traceroute.model

/** Echo round trips to one hop address, over the measuring rounds so far. */
data class HopStats(
    val sent: Int = 0,
    val received: Int = 0,
    val minMs: Float? = null,
    val maxMs: Float? = null,
    private val totalMs: Float = 0f,
) {
    val lossPercent: Int get() = if (sent == 0) 0 else ((sent - received) * 100) / sent

    val avgMs: Float? get() = if (received == 0) null else totalMs / received

    /** One more probe: its round trip in milliseconds, or null when nothing answered. */
    fun withSample(rttMs: Float?): HopStats =
        if (rttMs == null) {
            copy(sent = sent + 1)
        } else {
            copy(
                sent = sent + 1,
                received = received + 1,
                minMs = minMs?.let { minOf(it, rttMs) } ?: rttMs,
                maxMs = maxMs?.let { maxOf(it, rttMs) } ?: rttMs,
                totalMs = totalMs + rttMs,
            )
        }
}
