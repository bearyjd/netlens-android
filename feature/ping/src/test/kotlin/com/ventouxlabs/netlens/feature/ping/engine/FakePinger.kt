package com.ventouxlabs.netlens.feature.ping.engine

import com.ventouxlabs.netlens.core.network.IpVersion
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import com.ventouxlabs.netlens.feature.ping.model.PingResult

class FakePinger : Pinger {
    var results: List<PingResult> = emptyList()
    var continuousResults: List<PingResult> = emptyList()
    var error: Throwable? = null
    /** A fixed ping of one of these hosts gets this flow instead of [results]. */
    val flowsByHost = mutableMapOf<String, Flow<PingResult>>()
    val hosts = mutableListOf<String>()

    /** The IP version each run in [hosts] was given. */
    val versions = mutableListOf<IpVersion>()

    /** Names without an address of the chosen version. */
    var lacking: Set<String> = emptySet()

    override suspend fun lacksAddress(host: String, version: IpVersion) = host in lacking

    /**
     * Keep the flow open after emitting instead of completing, as a real ping process does
     * between replies. Needed by watchdog tests: completion cancels the watchdog, so a fake
     * that completes immediately can never observe silence.
     */
    var holdOpen: Boolean = false

    /** When set, supplies each continuous run in turn, so a test can feed replies as it goes. */
    var continuousRuns: (() -> Flow<PingResult>)? = null

    /**
     * Virtual-time delay before each emission. Watchdog-reset tests need a reply that arrives
     * *later* than t=0 — with instant emission, "the reply reset the silence clock" and "the
     * clock was never reset" produce identical timelines and the test passes either way.
     */
    var emitDelayMs: Long = 0L

    override fun ping(host: String, count: Int, version: IpVersion): Flow<PingResult> {
        hosts.add(host)
        versions.add(version)
        flowsByHost[host]?.let { return it }
        return flow {
            error?.let { throw it }
            results.forEach {
                if (emitDelayMs > 0) delay(emitDelayMs)
                emit(it)
            }
            if (holdOpen) awaitCancellation()
        }
    }

    override fun pingContinuous(host: String, version: IpVersion): Flow<PingResult> {
        hosts.add(host)
        versions.add(version)
        continuousRuns?.let { return it() }
        return flow {
            error?.let { throw it }
            continuousResults.forEach {
                if (emitDelayMs > 0) delay(emitDelayMs)
                emit(it)
            }
            if (holdOpen) awaitCancellation()
        }
    }
}
