package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.core.network.IpVersion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop

class FakeTracer : Tracer {
    var hops: List<TracerouteHop> = emptyList()
    var error: Throwable? = null

    /** Hosts a trace was actually run against. */
    val tracedHosts = mutableListOf<String>()

    /** The IP version each trace in [tracedHosts] was given. */
    val tracedVersions = mutableListOf<IpVersion>()

    /** Names without an address of the chosen version. */
    var lacking: Set<String> = emptySet()

    override suspend fun lacksAddress(host: String, version: IpVersion) = host in lacking

    /** Runs after the last hop, before the flow completes. */
    var beforeCompletion: () -> Unit = {}

    /** Addresses whose ping is answered. */
    var answering: Set<String> = emptySet()

    /** Addresses pinged outside a trace. */
    val pingedAddresses = mutableListOf<String>()

    /** Round trips handed out per address, one per call; an address with none left gets no answer. */
    val roundTrips = mutableMapOf<String, ArrayDeque<Float?>>()

    /** Addresses pinged for statistics, in call order. */
    val measuredAddresses = mutableListOf<String>()

    /** Runs as each statistics ping starts. */
    var onRoundTrip: () -> Unit = {}

    /** Set to hold every statistics ping open until it is completed. */
    var roundTripGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    /** Statistics pings that were cancelled while waiting on [roundTripGate]. */
    var cancelledRoundTrips = 0

    /** What answers a repeated probe per TTL, one per call; a TTL with none left gets no answer. */
    val ttlAnswers = mutableMapOf<Int, ArrayDeque<TtlAnswer?>>()

    /** Repeated probes as target and TTL, in call order. */
    val probes = mutableListOf<Pair<String, Int>>()

    /** Runs as each repeated probe starts. */
    var onProbe: () -> Unit = {}

    /** Set to hold every repeated probe open until it is completed. */
    var probeGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    /** Repeated probes running now, and the most there have been at once. */
    private var openProbes = 0
    var mostOpenProbes = 0

    override suspend fun probe(target: String, ttl: Int): TtlAnswer? {
        probes.add(target to ttl)
        onProbe()
        mostOpenProbes = maxOf(mostOpenProbes, ++openProbes)
        try {
            probeGate?.await()
        } finally {
            openProbes--
        }
        return ttlAnswers[ttl]?.removeFirstOrNull()
    }

    override suspend fun roundTrip(address: String): Float? {
        measuredAddresses.add(address)
        onRoundTrip()
        try {
            roundTripGate?.await()
        } catch (e: kotlinx.coroutines.CancellationException) {
            cancelledRoundTrips++
            throw e
        }
        return roundTrips[address]?.removeFirstOrNull()
    }

    override suspend fun replies(address: String): Boolean {
        pingedAddresses.add(address)
        return address in answering
    }

    override fun trace(host: String, maxHops: Int, version: IpVersion): Flow<TracerouteHop> = flow {
        tracedHosts.add(host)
        tracedVersions.add(version)
        error?.let { throw it }
        hops.forEach { emit(it) }
        beforeCompletion()
    }
}
