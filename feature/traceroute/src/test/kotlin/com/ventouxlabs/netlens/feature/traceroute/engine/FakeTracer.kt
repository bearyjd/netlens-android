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

    override fun trace(host: String, maxHops: Int): Flow<TracerouteHop> = flow {
        tracedHosts.add(host)
        error?.let { throw it }
        hops.forEach { emit(it) }
        beforeCompletion()
    }
}
