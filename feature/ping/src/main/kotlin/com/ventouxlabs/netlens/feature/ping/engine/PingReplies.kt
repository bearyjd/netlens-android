package com.ventouxlabs.netlens.feature.ping.engine

import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

/** The made-up reply reported in issue #236 took about 3 s. */
private const val REPLY_WAIT_MS = 5_000L

/** Whether one ping of [address] is answered. No answer, or no way to ping, is false. */
internal suspend fun Pinger.replies(address: String): Boolean =
    withTimeoutOrNull(REPLY_WAIT_MS) {
        ping(address, count = 1).catch { }.firstOrNull { !it.isTimeout }
    } != null
