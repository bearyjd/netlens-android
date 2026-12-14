package com.ventouxlabs.netlens.feature.traceroute.engine

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop

class FakeTracer : Tracer {
    var hops: List<TracerouteHop> = emptyList()
    var error: Throwable? = null

    /** Hosts a trace was actually run against. */
    val tracedHosts = mutableListOf<String>()

    /** Runs after the last hop, before the flow completes. */
    var beforeCompletion: () -> Unit = {}

    /** Addresses whose ping is answered. */
    var answering: Set<String> = emptySet()

    /** Addresses pinged outside a trace. */
    val pingedAddresses = mutableListOf<String>()

    override suspend fun replies(address: String): Boolean {
        pingedAddresses.add(address)
        return address in answering
    }

    override fun trace(host: String, maxHops: Int): Flow<TracerouteHop> = flow {
        tracedHosts.add(host)
        error?.let { throw it }
        hops.forEach { emit(it) }
        beforeCompletion()
    }
}
