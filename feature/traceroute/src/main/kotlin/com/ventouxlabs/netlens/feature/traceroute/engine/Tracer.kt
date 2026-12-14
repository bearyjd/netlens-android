package com.ventouxlabs.netlens.feature.traceroute.engine

import kotlinx.coroutines.flow.Flow
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop

interface Tracer {
    /** Fails with [PingFailedException] when ping cannot send a probe to [host]. */
    fun trace(host: String, maxHops: Int = 30): Flow<TracerouteHop>

    /** Whether one ping of [address] is answered by an echo reply. No answer, or no way to ping, is false. */
    suspend fun replies(address: String): Boolean
}

/** Ping gave up before sending anything, for example because the name has no address. */
class PingFailedException(output: String) : Exception(output.trim())
