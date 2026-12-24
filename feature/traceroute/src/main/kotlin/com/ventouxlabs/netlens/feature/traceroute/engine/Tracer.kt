package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.core.network.IpVersion
import kotlinx.coroutines.flow.Flow
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop

interface Tracer {
    /** Fails with [PingFailedException] when ping cannot send a probe to [host]. */
    fun trace(
        host: String,
        maxHops: Int = 30,
        version: IpVersion = IpVersion.AUTOMATIC,
    ): Flow<TracerouteHop>

    /** Whether [host] is a name with no address of the chosen [version], so a trace could only fail. */
    suspend fun lacksAddress(host: String, version: IpVersion): Boolean

    /** Whether one ping of [address] is answered by an echo reply. No answer, or no way to ping, is false. */
    suspend fun replies(address: String): Boolean

    /**
     * Round trip in milliseconds of one echo to [address], an IP literal. Null when nothing
     * answered, or when [address] is not a literal, so no name is ever resolved or passed on.
     */
    suspend fun roundTrip(address: String): Float?

    /**
     * What answers one probe sent towards [target], an IP literal, with a hop limit of [ttl]. Null
     * when nothing did, when [target] may not be pinged, or when the answer was that the destination
     * is unreachable: the router that says so need not be [ttl] hops away.
     */
    suspend fun probe(target: String, ttl: Int): TtlAnswer?
}

/** The address that answered a probe. [arrived] when it is the destination's own echo reply. */
data class TtlAnswer(val ip: String, val arrived: Boolean)

/** Ping gave up before sending anything, for example because the name has no address. */
class PingFailedException(output: String) : Exception(output.trim())
