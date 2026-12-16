package com.ventouxlabs.netlens.feature.traceroute.engine

import kotlinx.coroutines.flow.Flow
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop

interface Tracer {
    /** Fails with [PingFailedException] when ping cannot send a probe to [host]. */
    fun trace(host: String, maxHops: Int = 30): Flow<TracerouteHop>

    /** Whether one ping of [address] is answered by an echo reply. No answer, or no way to ping, is false. */
    suspend fun replies(address: String): Boolean

    /**
     * Round trip in milliseconds of one echo to [address], an IP literal. Null when nothing
     * answered, or when [address] is not a literal, so no name is ever resolved or passed on.
     */
    suspend fun roundTrip(address: String): Float?
}

/** Ping gave up before sending anything, for example because the name has no address. */
class PingFailedException(output: String) : Exception(output.trim())
