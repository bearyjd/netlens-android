package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.feature.traceroute.model.HopStats
import com.ventouxlabs.netlens.feature.traceroute.model.LaterAddress
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_HOP
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_TRACE
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop

/** One repeat of the trace's own probe: the same TTL towards the same address. */
internal data class RouteProbe(val ttl: Int, val target: String)

/**
 * The probes that look for other addresses on the route, one per TTL of the finished trace.
 *
 * Each goes to the address the trace probed at that TTL, never to the host name: a name with several
 * addresses could resolve to another server, whose different path would read as a route change.
 */
internal fun routeProbes(hops: List<TracerouteHop>): List<RouteProbe> {
    // A probe that could not be sent names no address; the trace's only one is then the right one.
    val onlyTarget = hops.mapNotNull { it.probedIp }.distinct().singleOrNull()
    return hops.mapNotNull { hop ->
        (hop.probedIp ?: onlyTarget)?.takeIf(::isPingable)?.let { RouteProbe(hop.hopNumber, it) }
    }
}

/** Every address on screen that may be pinged by itself, each once. */
internal fun addressesToPing(hops: List<TracerouteHop>): List<String> =
    addresses(hops).filter(::isPingable)

/** Every address on screen, each once. */
internal fun addresses(hops: List<TracerouteHop>): List<String> =
    hops.flatMap { hop -> listOfNotNull(hop.ip) + hop.laterAddresses.map { it.ip } }.distinct()

/**
 * [hops] with each address in [answers] that its TTL did not show yet, up to the limits. An address
 * is never replaced or removed. The destination also answers every probe sent past it, so its reply
 * counts only at the lowest TTL that reached it.
 */
internal fun withAnswers(hops: List<TracerouteHop>, answers: Map<RouteProbe, TtlAnswer?>): List<TracerouteHop> {
    val arrivalTtl = answers.entries
        .filter { it.value?.arrived == true }
        .groupBy({ it.key.target }, { it.key.ttl })
        .mapValues { (_, ttls) -> ttls.min() }
    val seen = answers.entries.mapNotNull { (probe, answer) ->
        answer?.takeUnless { it.arrived && probe.ttl > arrivalTtl.getValue(probe.target) }?.let { probe.ttl to it.ip }
    }.toMap()
    val locations = hops.flatMap { hop ->
        listOf(hop.ip to hop.location) + hop.laterAddresses.map { it.ip to it.location }
    }.toMap()

    var room = MAX_LATER_ADDRESSES_PER_TRACE - hops.sumOf { it.laterAddresses.size }
    return hops.map { hop ->
        val ip = seen[hop.hopNumber]
        if (ip == null || ip == hop.ip || hop.laterAddresses.any { it.ip == ip } ||
            hop.laterAddresses.size >= MAX_LATER_ADDRESSES_PER_HOP || room <= 0
        ) {
            return@map hop
        }
        room--
        hop.copy(laterAddresses = hop.laterAddresses + LaterAddress(ip, location = locations[ip]))
    }
}

/**
 * [hops] with one more sample for each address in [samples]. Statistics belong to an address, so one
 * that is on screen at several TTLs has the same numbers at each, and two never share theirs.
 */
internal fun withSamples(hops: List<TracerouteHop>, samples: Map<String, Float?>): List<TracerouteHop> {
    val before = hops.flatMap { hop ->
        listOf(hop.ip to hop.stats) + hop.laterAddresses.map { it.ip to it.stats }
    }.filter { it.second != null }.toMap()

    fun updated(ip: String?, current: HopStats?): HopStats? =
        if (ip == null || ip !in samples) current else (before[ip] ?: HopStats()).withSample(samples[ip])

    return hops.map { hop ->
        hop.copy(
            stats = updated(hop.ip, hop.stats),
            laterAddresses = hop.laterAddresses.map { it.copy(stats = updated(it.ip, it.stats)) },
        )
    }
}
