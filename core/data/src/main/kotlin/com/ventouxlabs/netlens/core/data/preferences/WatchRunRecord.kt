package com.ventouxlabs.netlens.core.data.preferences

/** How the latest background watch run ended. Stored by name, so do not rename an entry. */
enum class WatchRunResult {
    /** Probed the watched network and recorded what answered. */
    SWEPT,

    /** A VPN would have handled the probes, so nothing was recorded. */
    SKIPPED_BY_VPN,

    /** The phone was not on a network the user watches (or its identity could not be told). */
    NOT_ON_WATCHED_NETWORK,

    /** An error ended the run; the last retry gave up. */
    FAILED,

    /** A certificate-based watch covers this subnet, but no watched identity matched. */
    COULD_NOT_VERIFY,
}

/** Epoch millis; null where nothing has happened yet. */
data class WatchRunRecord(
    val lastSweptAt: Long? = null,
    val lastAttemptAt: Long? = null,
    val lastResult: WatchRunResult? = null,
)
