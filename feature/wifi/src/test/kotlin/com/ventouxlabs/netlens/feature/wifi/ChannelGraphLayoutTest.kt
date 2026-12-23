package com.ventouxlabs.netlens.feature.wifi

import com.ventouxlabs.netlens.feature.wifi.engine.ChannelCalculator
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.ui.ChannelGraphLayout
import com.ventouxlabs.netlens.feature.wifi.ui.channelGraphLayout
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.Executable

class ChannelGraphLayoutTest {

    private data class Case(val name: String, val network: WifiNetwork, val curves: List<Pair<Float, Float>>)

    @Test
    fun `curves cover the range the network occupies`() {
        listOf(
            Case("20 MHz", network(5180), listOf(34f to 38f)),
            Case("channel 169", network(5845), listOf(167f to 171f)),
            Case("channel 173", network(5865), listOf(171f to 175f)),
            Case("channel 177", network(5885), listOf(175f to 179f)),
            Case("40 MHz, upper primary", network(5200, 40), listOf(34f to 42f)),
            Case("80 MHz, last primary", network(5240, 80), listOf(34f to 50f)),
            Case("160 MHz, sixth primary", network(5280, 160), listOf(34f to 66f)),
            Case("80+80 MHz", network(5180, 160, 5210, 5775), listOf(34f to 50f, 147f to 163f)),
            Case("320 MHz with a centre", network(6135, 320, 6185, 6105), listOf(-1f to 63f)),
            Case("320 MHz without a centre", network(6135, 320), listOf(35f to 39f)),
            Case("2.4 GHz 40 MHz upwards", network(2412, 40, 2422), listOf(-1f to 7f)),
            Case("2.4 GHz 40 MHz downwards", network(2462, 40, 2452), listOf(5f to 13f)),
            Case("2.4 GHz 40 MHz without a centre", network(2437, 40), listOf(4f to 8f)),
            Case("unknown width", network(5180, 0), listOf(34f to 38f)),
        ).map { case ->
            Executable {
                assertEquals(case.curves, layout(case.network).curves.map { it.start to it.end }, case.name)
            }
        }.let(::assertAll)
    }

    @Test
    fun `the axis holds every curve from end to end`() {
        val layout = layout(network(5240, 80), network(5885), network(5500, 160))

        assertEquals(34f, layout.start)
        assertEquals(179f, layout.end)
        assertEquals(0f, layout.fraction(34f))
        assertEquals(1f, layout.fraction(179f))
        assertEquals((40..160 step 20).toList(), layout.ticks.map { it.channel })
    }

    @Test
    fun `channel 14 sits apart from channel 13`() {
        val layout = layout(network(2412), network(2472), network(2484))

        assertEquals(15.4f, layout.curves.last().centre, 0.001f)
        assertEquals((1..14).toList(), layout.ticks.map { it.channel })
        assertEquals(15.4f, layout.ticks.last().position, 0.001f)
        assertEquals(17.4f, layout.end, 0.001f)
        assertEquals(13, layout(network(2472)).ticks.last().channel)
    }

    @Test
    fun `6 GHz channel 2 sits below channel 1`() {
        val layout = layout(network(5955), network(5935))

        assertEquals(listOf(-1f to 3f, -5f to -1f), layout.curves.map { it.start to it.end })
        assertEquals(listOf(2 to -3f, 1 to 1f, 3 to 3f), layout.ticks.map { it.channel to it.position })
    }

    @Test
    fun `mixed bands are placed by primary channel number`() {
        val layout = layout(network(2484), network(5935), network(5240, 80), network(6135, 320, 6265))

        assertEquals(listOf(12f to 16f, 0f to 4f, 34f to 50f, 31f to 95f), layout.curves.map { it.start to it.end })
        assertEquals(0f to 95f, layout.start to layout.end)
        assertEquals((10..90 step 10).toList(), layout.ticks.map { it.channel })
        assertEquals(layout.ticks.map { it.channel.toFloat() }, layout.ticks.map { it.position })
    }

    @Test
    fun `a network on no known band stays at channel 0`() {
        assertEquals(listOf(-2f to 2f), layout(network(58320, 0)).curves.map { it.start to it.end })
    }

    @Test
    fun `there is no layout without networks`() {
        assertNull(channelGraphLayout(emptyList()))
    }

    private fun layout(vararg networks: WifiNetwork): ChannelGraphLayout =
        requireNotNull(channelGraphLayout(networks.toList()))

    private fun network(frequency: Int, width: Int = 20, centre0: Int = 0, centre1: Int = 0) = WifiNetwork(
        ssid = "Home",
        bssid = "aa:bb:cc:dd:ee:01",
        frequency = frequency,
        channelNumber = ChannelCalculator.frequencyToChannel(frequency),
        channelWidth = width,
        level = -45,
        security = "WPA2",
        capabilities = "",
        centerFrequency0 = centre0,
        centerFrequency1 = centre1,
    )
}
