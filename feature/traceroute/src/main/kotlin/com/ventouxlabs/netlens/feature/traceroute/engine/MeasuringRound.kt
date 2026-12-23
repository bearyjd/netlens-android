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
 * [hops] with each address in [answers] that its TTL did not show yet, up to the limits. The hops and
 * addresses of the finished trace are never changed.
 *
 * The destination also answers every probe sent past it, so its reply counts only at the lowest TTL
 * that reached it, and not at all when that TTL or a lower one already shows the address. A lost
 * probe can put it too high in one round, so when it arrives lower in a later round, the later
 * address moves down with its statistics and location. This is the only case in which a later address
 * is removed. It stays where it is while the lower TTL has no room for it.
 */
internal fun withAnswers(hops: List<TracerouteHop>, answers: Map<RouteProbe, TtlAnswer?>): List<TracerouteHop> {
    // By the address that replied: a name with several addresses has a destination for each.
    val arrivalTtl = answers.entries
        .mapNotNull { (probe, answer) -> answer?.takeIf { it.arrived }?.let { it.ip to probe.ttl } }
        .sortedBy { it.second }
        .distinctBy { it.first }
        .toMap()
    // Moves come first, so the room that they free is there for the new addresses.
    val moved = arrivalTtl.entries.fold(hops) { current, (ip, ttl) -> movedDown(current, ip, ttl) }
    val seen = answers.entries.mapNotNull { (probe, answer) ->
        answer
            ?.takeUnless { it.arrived && (probe.ttl > arrivalTtl.getValue(it.ip) || shownUpTo(moved, it.ip, probe.ttl)) }
            ?.let { probe.ttl to it.ip }
    }.toMap()
    val locations = moved.flatMap { hop ->
        listOf(hop.ip to hop.location) + hop.laterAddresses.map { it.ip to it.location }
    }.toMap()

    var room = MAX_LATER_ADDRESSES_PER_TRACE - moved.sumOf { it.laterAddresses.size }
    return moved.map { hop ->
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

/** Whether [ip] is on screen at [ttl] or below it. */
private fun shownUpTo(hops: List<TracerouteHop>, ip: String, ttl: Int): Boolean =
    addresses(hops.filter { it.hopNumber <= ttl }).contains(ip)

/**
 * [hops] with the later address [ip] taken from above [ttl] and put at [ttl]. Unchanged when there is
 * none above, when [ip] is already shown at [ttl] or below, or when the hop at [ttl] is full.
 */
private fun movedDown(hops: List<TracerouteHop>, ip: String, ttl: Int): List<TracerouteHop> {
    val above = hops.filter { it.hopNumber > ttl }.flatMap { it.laterAddresses }.firstOrNull { it.ip == ip }
    val hasRoom = hops.any { it.hopNumber == ttl && it.laterAddresses.size < MAX_LATER_ADDRESSES_PER_HOP }
    if (above == null || !hasRoom || shownUpTo(hops, ip, ttl)) return hops
    return hops.map { hop ->
        when {
            hop.hopNumber == ttl -> hop.copy(laterAddresses = hop.laterAddresses + above)
            hop.hopNumber > ttl -> hop.copy(laterAddresses = hop.laterAddresses.filterNot { it.ip == ip })
            else -> hop
        }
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
