package com.ventouxlabs.netlens.feature.ping.engine

import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * A continuous ping that stops its process while paused and starts a new one afterwards, tagging
 * each result with its [PingResult.segment]. Completes when a process ends by itself.
 *
 * [toggles] counts the pauses and resumes so far, so it is odd while paused. A count rather than a
 * flag, so a pause undone before this coroutine ran is still seen.
 */
internal fun Pinger.pausableContinuous(
    host: String,
    version: IpVersion,
    toggles: StateFlow<Int>,
): Flow<PingResult> = channelFlow {
    var segment = 0
    while (true) {
        val tag = segment
        var pausedIt = false
        val run = launch { pingContinuous(host, version).collect { send(it.copy(segment = tag)) } }
        val pauseWatch = launch {
            toggles.first { it > 2 * tag }
            pausedIt = true
            run.cancel()
        }
        run.join()
        pauseWatch.cancel()
        if (!pausedIt) break
        toggles.first { it >= 2 * tag + 2 }
        segment++
    }
}
