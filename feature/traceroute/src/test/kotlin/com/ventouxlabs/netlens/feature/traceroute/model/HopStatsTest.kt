package com.ventouxlabs.netlens.feature.traceroute.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class HopStatsTest {

    @Test
    fun `no probes means no loss and no times`() {
        val stats = HopStats()

        assertEquals(0, stats.lossPercent)
        assertNull(stats.avgMs)
        assertNull(stats.minMs)
    }

    @Test
    fun `replies give minimum, average and maximum`() {
        val stats = listOf(10f, 20f, 30f).fold(HopStats()) { s, rtt -> s.withSample(rtt) }

        assertEquals(3, stats.sent)
        assertEquals(3, stats.received)
        assertEquals(10f, stats.minMs)
        assertEquals(20f, stats.avgMs)
        assertEquals(30f, stats.maxMs)
        assertEquals(0, stats.lossPercent)
    }

    @Test
    fun `a probe with no answer counts as sent and lost but not in the times`() {
        val stats = listOf(10f, null, 30f, null).fold(HopStats()) { s, rtt -> s.withSample(rtt) }

        assertEquals(4, stats.sent)
        assertEquals(2, stats.received)
        assertEquals(50, stats.lossPercent)
        assertEquals(20f, stats.avgMs)
    }

    @Test
    fun `a hop that never answers has loss and no times`() {
        val stats = listOf<Float?>(null, null, null).fold(HopStats()) { s, rtt -> s.withSample(rtt) }

        assertEquals(100, stats.lossPercent)
        assertNull(stats.avgMs)
        assertNull(stats.maxMs)
    }

    @Test
    fun `loss is rounded down, so one lost probe of three is 33 percent`() {
        val stats = listOf(10f, null, 30f).fold(HopStats()) { s, rtt -> s.withSample(rtt) }

        assertEquals(33, stats.lossPercent)
    }

    @Test
    fun `the minimum follows descending samples`() {
        val stats = listOf(30f, 20f, 10f).fold(HopStats()) { s, rtt -> s.withSample(rtt) }

        assertEquals(10f, stats.minMs)
        assertEquals(30f, stats.maxMs)
    }
}
