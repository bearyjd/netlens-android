package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.feature.traceroute.model.HopLocation
import com.ventouxlabs.netlens.feature.traceroute.model.HopStats
import com.ventouxlabs.netlens.feature.traceroute.model.LaterAddress
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_TRACE
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MeasuringRoundTest {

    private val target = "93.184.216.34"

    @Test
    fun `an address at several TTLs has the same numbers at each`() {
        val router = "192.0.2.1"
        var hops = listOf(TracerouteHop(hopNumber = 1, ip = router), TracerouteHop(hopNumber = 2, isTimeout = true))
        hops = withSamples(hops, mapOf(router to 4f))
        hops = withSamples(hops, mapOf(router to null))
        hops = listOf(hops[0], hops[1].copy(laterAddresses = listOf(LaterAddress(router))))

        hops = withSamples(hops, mapOf(router to 6f))

        assertEquals(3, hops[0].stats!!.sent)
        assertEquals(2, hops[0].stats!!.received)
        assertEquals(hops[0].stats, hops[1].laterAddresses.single().stats)
    }

    @Test
    fun `a hop that names no probed address is probed at the only one of the trace`() {
        val hops = listOf(TracerouteHop(hopNumber = 1), TracerouteHop(hopNumber = 2, probedIp = target))

        assertEquals(listOf(RouteProbe(1, target), RouteProbe(2, target)), routeProbes(hops))
    }

    @Test
    fun `a hop that names no probed address is left out when the trace had several`() {
        val hops = listOf(
            TracerouteHop(hopNumber = 1),
            TracerouteHop(hopNumber = 2, probedIp = target),
            TracerouteHop(hopNumber = 3, probedIp = "93.184.216.35"),
        )

        assertEquals(listOf(2, 3), routeProbes(hops).map { it.ttl })
    }

    /** A finished trace of [length] hops to [target], one router per hop before it. */
    private fun traced(length: Int = 8) = (1..length).map {
        TracerouteHop(hopNumber = it, ip = if (it == length) target else "10.0.0.$it", probedIp = target)
    }

    private fun arrivals(vararg ttls: Int, address: String = target) =
        ttls.associate { RouteProbe(it, address) to TtlAnswer(address, arrived = true) }

    private fun routers(vararg answers: Pair<Int, String>) =
        answers.associate { (ttl, ip) -> RouteProbe(ttl, target) to TtlAnswer(ip, arrived = false) }

    private fun List<TracerouteHop>.laterTtls(ip: String = target) =
        filter { hop -> hop.laterAddresses.any { it.ip == ip } }.map { it.hopNumber }

    private fun List<TracerouteHop>.withLater(ttl: Int, vararg ips: String) =
        map { hop -> if (hop.hopNumber == ttl) hop.copy(laterAddresses = ips.map { LaterAddress(it) }) else hop }

    @Test
    fun `the destination moves down when a later round reaches it at a lower TTL`() {
        val trace = traced()
        val first = withAnswers(trace, arrivals(7, 8))
        assertEquals(listOf(7), first.laterTtls())

        val second = withAnswers(first, arrivals(6, 7, 8))

        assertEquals(listOf(6), second.laterTtls())
        assertEquals(trace, second.map { it.copy(laterAddresses = emptyList()) })
    }

    @Test
    fun `the destination is not added above a TTL that a round already found it at`() {
        val first = withAnswers(traced(), arrivals(6, 7, 8))

        assertEquals(listOf(6), withAnswers(first, arrivals(7, 8)).laterTtls())
    }

    @Test
    fun `the destination is not added above the hop where the trace found it`() {
        val trace = traced(length = 6) + TracerouteHop(hopNumber = 7, isTimeout = true)

        assertEquals(trace, withAnswers(trace, arrivals(7)))
    }

    @Test
    fun `a moved destination keeps its statistics and location`() {
        val other = "93.184.216.35"
        val location = HopLocation(city = "Boston", country = "US")
        val stats = HopStats().withSample(5f).withSample(null)
        val hops = traced().map { hop ->
            if (hop.hopNumber != 7) return@map hop
            hop.copy(laterAddresses = listOf(LaterAddress(other, location, stats)))
        }

        val result = withAnswers(hops, arrivals(6, address = other))

        assertEquals(listOf(6), result.laterTtls(other))
        assertEquals(LaterAddress(other, location, stats), result[5].laterAddresses.single())
    }

    @Test
    fun `a destination can move while the trace is at its limit`() {
        var hops = traced()
        for (ttl in 1..3) hops = hops.withLater(ttl, "192.0.2.${ttl}1", "192.0.2.${ttl}2", "192.0.2.${ttl}3")
        hops = hops.withLater(7, target)

        val result = withAnswers(hops, arrivals(6) + routers(4 to "198.51.100.1"))

        assertEquals(listOf(6), result.laterTtls())
        assertEquals(MAX_LATER_ADDRESSES_PER_TRACE, result.sumOf { it.laterAddresses.size })
        assertEquals(emptyList<Int>(), result.laterTtls("198.51.100.1"))
    }

    @Test
    fun `a destination that leaves a full hop makes room there`() {
        val hops = traced().withLater(7, target, "192.0.2.1", "192.0.2.2")

        val result = withAnswers(hops, arrivals(6) + routers(7 to "192.0.2.3"))

        assertEquals(listOf("192.0.2.1", "192.0.2.2", "192.0.2.3"), result[6].laterAddresses.map { it.ip })
    }

    @Test
    fun `a destination stays where it is while the lower hop is full`() {
        val hops = traced().withLater(6, "192.0.2.1", "192.0.2.2", "192.0.2.3").withLater(7, target)

        assertEquals(hops, withAnswers(hops, arrivals(6, 7)))
    }

    @Test
    fun `a router found at a lower hop stays at the higher one too`() {
        val router = "192.0.2.1"
        val first = withAnswers(traced(), routers(5 to router))

        val second = withAnswers(first, routers(3 to router))

        assertEquals(listOf(3, 5), second.laterTtls(router))
        assertEquals(listOf(3, 5, 6), withAnswers(second, routers(6 to router)).laterTtls(router))
    }
}
