package com.ventouxlabs.netlens.feature.wifi.engine

import com.ventouxlabs.netlens.feature.wifi.model.SignalQuality
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import kotlin.math.abs

enum class ChannelCrowding { NONE_SEEN, LIGHT, MODERATE, HEAVY }

/** How crowded one 20 MHz channel is, judged only by the [networks] heard overlapping it. */
data class ChannelRating(val channel: Int, val crowding: ChannelCrowding, val networks: Int)

data class BandRating(
    val band: WifiBand,
    val channels: List<ChannelRating>,
    /** Networks counted on their primary 20 MHz only, because their full range is not known. */
    val partiallyKnown: Int,
)

/**
 * Rates every 20 MHz channel of one band from a finished scan.
 *
 * A network adds its signal strength (0..1 on the graph axis) times the share of the channel it
 * covers. The sum only orders channels into coarse levels; it is not airtime or throughput.
 */
object ChannelRater {

    private const val CHANNEL_MHZ = 20
    private const val HALF_CHANNEL_MHZ = CHANNEL_MHZ / 2
    private const val MODERATE_FROM = 1f
    private const val HEAVY_FROM = 2.5f
    private const val CHANNEL_14_MHZ = 2484

    private val TWO_GHZ_CHANNELS = (2412..2472 step 5).toList()
    private val FIVE_GHZ_CHANNELS =
        (5180..5320 step 20).toList() + (5500..5720 step 20) + (5745..5825 step 20)
    private val SIX_GHZ_CHANNELS = (5955..7115 step 20).toList()

    /** Runs of 5 and 6 GHz spectrum in which wide channels sit at fixed multiples of their width. */
    private val BLOCK_RUNS = listOf(
        Span(5170, 5330),
        Span(5490, 5730),
        Span(5735, 5895),
        Span(5945, 7125),
    )

    /** Null for [WifiBand.ALL], and when no network was seen on [band]: nothing to rate then. */
    fun rate(networks: List<WifiNetwork>, band: WifiBand): BandRating? {
        if (band == WifiBand.ALL) return null
        val onBand = networks.filter { ChannelCalculator.bandForFrequency(it.frequency) == band }
        if (onBand.isEmpty()) return null

        val ranges = onBand.map { it to occupiedRange(it) }
        val channels = channelFrequencies(band, onBand).map { frequency ->
            val channel = primary(frequency)
            var score = 0f
            var count = 0
            for ((network, range) in ranges) {
                val overlapMhz = range.spans.sumOf { it.overlapMhz(channel) }
                if (overlapMhz == 0) continue
                count++
                score += SignalQuality.normalize(network.level) * overlapMhz / CHANNEL_MHZ
            }
            ChannelRating(ChannelCalculator.frequencyToChannel(frequency), crowding(score, count), count)
        }
        return BandRating(band, channels, ranges.count { (_, range) -> !range.complete })
    }

    private fun crowding(score: Float, count: Int): ChannelCrowding = when {
        count == 0 -> ChannelCrowding.NONE_SEEN
        score >= HEAVY_FROM -> ChannelCrowding.HEAVY
        score >= MODERATE_FROM -> ChannelCrowding.MODERATE
        else -> ChannelCrowding.LIGHT
    }

    private fun channelFrequencies(band: WifiBand, networks: List<WifiNetwork>): List<Int> = when (band) {
        WifiBand.ALL -> emptyList()
        // Channel 14 exists only in Japan, so it is listed only where it was heard.
        WifiBand.TWO_GHZ ->
            if (networks.any { it.frequency == CHANNEL_14_MHZ }) {
                TWO_GHZ_CHANNELS + CHANNEL_14_MHZ
            } else {
                TWO_GHZ_CHANNELS
            }
        WifiBand.FIVE_GHZ -> FIVE_GHZ_CHANNELS
        WifiBand.SIX_GHZ -> SIX_GHZ_CHANNELS
    }

    /**
     * [WifiNetwork.frequency] is the primary 20 MHz channel, not the middle of a wide one. Up to
     * 160 MHz the 5/6 GHz blocks are fixed, so the primary gives the range; that avoids centre
     * frequencies, whose meaning for 160 MHz differs between Android versions. 40 MHz on 2.4 GHz
     * and 320 MHz can sit in two places and need the reported centre.
     */
    private fun occupiedRange(network: WifiNetwork): OccupiedRange {
        val primary = primary(network.frequency)
        val width = network.channelWidth
        val twoGhz = ChannelCalculator.bandForFrequency(network.frequency) == WifiBand.TWO_GHZ
        val spans = when {
            width == CHANNEL_MHZ -> listOf(primary)
            width == 160 && isSplit(network) -> splitSpans(primary, network)
            (twoGhz && width == 40) || width == 320 -> centred(network.centerFrequency0, width)
                .takeIf { primary in it }
                ?.let(::listOf)
            !twoGhz && (width == 40 || width == 80 || width == 160) -> block(primary, width)?.let(::listOf)
            else -> null
        }
        return OccupiedRange(spans ?: listOf(primary), complete = spans != null)
    }

    /** 80+80 MHz: the two centres are further apart than halves of one 160 MHz channel can be. */
    private fun isSplit(network: WifiNetwork): Boolean =
        network.centerFrequency0 > 0 && network.centerFrequency1 > 0 &&
            abs(network.centerFrequency0 - network.centerFrequency1) > 80

    private fun splitSpans(primary: Span, network: WifiNetwork): List<Span>? =
        listOf(centred(network.centerFrequency0, 80), centred(network.centerFrequency1, 80))
            .takeIf { spans -> spans.any { primary in it } }

    private fun block(primary: Span, width: Int): Span? {
        val run = BLOCK_RUNS.firstOrNull { primary in it } ?: return null
        val start = run.start + (primary.start - run.start) / width * width
        return Span(start, start + width).takeIf { primary in it && it in run }
    }

    private fun primary(frequency: Int) = Span(frequency - HALF_CHANNEL_MHZ, frequency + HALF_CHANNEL_MHZ)

    private fun centred(centre: Int, width: Int) = Span(centre - width / 2, centre + width / 2)

    private class OccupiedRange(val spans: List<Span>, val complete: Boolean)

    private data class Span(val start: Int, val end: Int) {
        operator fun contains(other: Span) = other.start >= start && other.end <= end

        fun overlapMhz(other: Span) = (minOf(end, other.end) - maxOf(start, other.start)).coerceAtLeast(0)
    }
}

/** Neighbouring channels joined as `36–48`; a gap in the band's numbering starts a new run. */
internal fun channelRuns(channels: List<Int>, band: WifiBand): String {
    val step = if (band == WifiBand.TWO_GHZ) 1 else 4
    val runs = mutableListOf<IntRange>()
    for (channel in channels) {
        val last = runs.lastOrNull()
        if (last != null && channel == last.last + step) {
            runs[runs.lastIndex] = last.first..channel
        } else {
            runs += channel..channel
        }
    }
    return runs.joinToString(", ") { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" }
}
