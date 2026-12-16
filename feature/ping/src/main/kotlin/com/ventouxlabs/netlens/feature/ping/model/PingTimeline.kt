package com.ventouxlabs.netlens.feature.ping.model

/** A time the user paused the run, so that nothing was sent. */
data class PingPause(
    /** The [PingResult.segment] this pause ended. */
    val segment: Int,
    /** Null while still paused. */
    val durationMs: Long? = null,
)

/** Why a reply is the first one after a break. Neither says anything about the host during it. */
enum class Recovery {
    AFTER_NO_REPLY,
    AFTER_PAUSE,
}

sealed interface PingTimelineEntry {
    data class Sample(val result: PingResult, val recovery: Recovery? = null) : PingTimelineEntry
    data class Unsampled(val pause: PingPause) : PingTimelineEntry
}

/** [results] in order, with each pause where it happened and the first reply after a break marked. */
internal fun pingTimeline(results: List<PingResult>, pauses: List<PingPause>): List<PingTimelineEntry> {
    val entries = mutableListOf<PingTimelineEntry>()
    var nextPause = 0
    var broken: Recovery? = null

    fun addPausesBefore(segment: Int) {
        while (nextPause < pauses.size && pauses[nextPause].segment < segment) {
            entries += PingTimelineEntry.Unsampled(pauses[nextPause++])
            broken = Recovery.AFTER_PAUSE
        }
    }

    results.forEach { result ->
        addPausesBefore(result.segment)
        entries += PingTimelineEntry.Sample(result, recovery = broken.takeUnless { result.isTimeout })
        broken = if (result.isTimeout) Recovery.AFTER_NO_REPLY else null
    }
    addPausesBefore(Int.MAX_VALUE)
    return entries
}
