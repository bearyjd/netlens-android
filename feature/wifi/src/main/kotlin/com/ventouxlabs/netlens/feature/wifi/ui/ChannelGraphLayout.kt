package com.ventouxlabs.netlens.feature.wifi.ui

import com.ventouxlabs.netlens.feature.wifi.engine.ChannelCalculator
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelRater
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import kotlin.math.ceil
import kotlin.math.floor

/** One hump of the graph. Positions are in channel numbers, which are 5 MHz apart. */
internal data class ChannelCurve(val network: WifiNetwork, val start: Float, val end: Float) {
    val centre: Float get() = (start + end) / 2f
    val width: Float get() = end - start
}

internal data class ChannelTick(val channel: Int, val position: Float)

internal data class ChannelGraphLayout(val curves: List<ChannelCurve>, val ticks: List<ChannelTick>) {
    val start: Float = curves.minOf { it.start }
    val end: Float = curves.maxOf { it.end }
    val width: Float get() = end - start

    /** Where [position] falls between the ends of the axis, 0..1. */
    fun fraction(position: Float): Float = (position - start) / width
}

private const val CHANNEL_STEP_MHZ = 5f

/**
 * Places every network over the range [ChannelRater] rates it on; null when there is none.
 *
 * On one band the axis is true to frequency, so 2.4 GHz channel 14 and 6 GHz channel 2 sit where
 * they really are and their labels go with them. With several bands the same numbers mean
 * different frequencies, so each network is placed from the number of its primary channel.
 */
internal fun channelGraphLayout(networks: List<WifiNetwork>): ChannelGraphLayout? {
    if (networks.isEmpty()) return null
    val band = networks.map { ChannelCalculator.bandForFrequency(it.frequency) }.distinct()
        .singleOrNull() ?: WifiBand.ALL
    val curves = networks.flatMap { network ->
        val primary = position(network.frequency, band) ?: network.channelNumber.toFloat()
        ChannelRater.occupiedRange(network).spans.map { span ->
            ChannelCurve(
                network = network,
                start = primary + (span.start - network.frequency) / CHANNEL_STEP_MHZ,
                end = primary + (span.end - network.frequency) / CHANNEL_STEP_MHZ,
            )
        }
    }
    return ChannelGraphLayout(curves, ticks(band, curves.minOf { it.start }, curves.maxOf { it.end }))
}

/** Null for [WifiBand.ALL], which has no single frequency scale. */
private fun position(frequency: Int, band: WifiBand): Float? {
    val channelZero = when (band) {
        WifiBand.ALL -> return null
        WifiBand.TWO_GHZ -> 2407
        WifiBand.FIVE_GHZ -> 5000
        WifiBand.SIX_GHZ -> 5950
    }
    return (frequency - channelZero) / CHANNEL_STEP_MHZ
}

private fun ticks(band: WifiBand, start: Float, end: Float): List<ChannelTick> {
    val range = end - start
    val step = when {
        band == WifiBand.TWO_GHZ -> 1
        range > 100 -> 20
        range > 40 -> 10
        range > 15 -> 5
        else -> 1
    }
    // The one channel per band whose number does not give its place on the axis.
    val outOfPlace = when (band) {
        WifiBand.TWO_GHZ -> 2484
        WifiBand.SIX_GHZ -> 5935
        else -> null
    }?.let { ChannelTick(ChannelCalculator.frequencyToChannel(it), requireNotNull(position(it, band))) }
    val last = if (band == WifiBand.TWO_GHZ) 13 else floor(end).toInt()
    val regular = (ceil(start).toInt().coerceAtLeast(1)..last)
        .filter { it % step == 0 && it != outOfPlace?.channel }
        .map { ChannelTick(it, it.toFloat()) }
    return (regular + listOfNotNull(outOfPlace))
        .filter { it.position in start..end }
        .sortedBy { it.position }
}
