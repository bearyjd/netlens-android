package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.feature.traceroute.model.LaterAddress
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
}
