package com.ventouxlabs.netlens.feature.wifi

import com.ventouxlabs.netlens.feature.wifi.engine.BandRating
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelCalculator
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelCrowding
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelRater
import com.ventouxlabs.netlens.feature.wifi.engine.channelRuns
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChannelRaterTest {

    private data class Range(
        val name: String,
        val frequency: Int,
        val width: Int,
        val centre0: Int,
        val centre1: Int,
        val covered: List<Int>,
        val partial: Int = 0,
    )

    @Test
    fun `a network counts on every channel its width overlaps`() {
        listOf(
            Range("2.4 GHz overlaps three channels each side", 2437, 20, 0, 0, (3..9).toList()),
            Range("2.4 GHz band edge", 2412, 20, 0, 0, (1..4).toList()),
            Range("channel 14 is listed once heard", 2484, 20, 0, 0, listOf(12, 13, 14)),
            Range("2.4 GHz 40 MHz upwards", 2412, 40, 2422, 0, (1..8).toList()),
            Range("2.4 GHz 40 MHz downwards", 2462, 40, 2452, 0, (4..13).toList()),
            Range("2.4 GHz 40 MHz without a centre", 2437, 40, 0, 0, (3..9).toList(), partial = 1),
            Range("5 GHz 20 MHz", 5180, 20, 0, 0, listOf(36)),
            Range("40 MHz with the upper channel as primary", 5200, 40, 0, 0, listOf(36, 40)),
            Range("80 MHz with the last channel as primary", 5240, 80, 0, 0, listOf(36, 40, 44, 48)),
            Range("80 MHz above the 5.6 GHz gap", 5765, 80, 0, 0, listOf(149, 153, 157, 161)),
            Range("5 GHz channel few countries allow", 5845, 20, 0, 0, listOf(169)),
            Range("5 GHz channel 173", 5865, 20, 0, 0, listOf(173)),
            Range("5 GHz channel 177", 5885, 20, 0, 0, listOf(177)),
            Range("40 MHz with channel 169 as primary", 5845, 40, 0, 0, listOf(165, 169)),
            Range("80 MHz with channel 177 as primary", 5885, 80, 0, 0, listOf(165, 169, 173, 177)),
            Range("160 MHz with channel 173 as primary", 5865, 160, 0, 0, (149..177 step 4).toList()),
            Range("80 MHz reaching past channel 165", 5825, 80, 0, 0, listOf(165, 169, 173, 177)),
            Range("80 MHz from channel 100", 5500, 80, 0, 0, listOf(100, 104, 108, 112)),
            Range("80 MHz up to channel 144", 5720, 80, 0, 0, listOf(132, 136, 140, 144)),
            Range("160 MHz from channel 100", 5500, 160, 0, 0, (100..128 step 4).toList()),
            Range("160 MHz", 5260, 160, 0, 0, listOf(36, 40, 44, 48, 52, 56, 60, 64)),
            Range("160 MHz reported as an 80 MHz centre", 5180, 160, 5210, 5250, listOf(36, 40, 44, 48, 52, 56, 60, 64)),
            Range("80+80 MHz", 5180, 160, 5210, 5775, listOf(36, 40, 44, 48, 149, 153, 157, 161)),
            Range("160 MHz where no such block exists", 5660, 160, 0, 0, listOf(132), partial = 1),
            Range("6 GHz 80 MHz", 6135, 80, 0, 0, listOf(33, 37, 41, 45)),
            Range("6 GHz 160 MHz", 5955, 160, 0, 0, (1..29 step 4).toList()),
            Range("6 GHz channel 2", 5935, 20, 0, 0, listOf(2)),
            Range("320 MHz with its centre first, as documented", 6135, 320, 6265, 0, (33..93 step 4).toList()),
            Range("320 MHz with the primary 160 MHz centre first, upper half", 6135, 320, 6185, 6105, (1..61 step 4).toList()),
            Range("320 MHz with the primary 160 MHz centre first, lower half", 6055, 320, 6025, 6105, (1..61 step 4).toList()),
            Range("320 MHz with only the primary 160 MHz centre", 6135, 320, 6185, 0, listOf(37), partial = 1),
            Range("320 MHz whose centre does not fit the primary", 6135, 320, 6185, 6745, listOf(37), partial = 1),
            Range("320 MHz without a centre", 6135, 320, 0, 0, listOf(37), partial = 1),
            Range("unknown width", 5180, 0, 0, 0, listOf(36), partial = 1),
            Range("width no Wi-Fi channel has", 5180, 60, 0, 0, listOf(36), partial = 1),
        ).forEach { case ->
            val rating = rate(network(case.frequency, case.width, centre0 = case.centre0, centre1 = case.centre1))
            assertEquals(case.covered, rating.channels.filter { it.networks > 0 }.map { it.channel }, case.name)
            assertEquals(case.partial, rating.partiallyKnown, case.name)
        }
    }

    @Test
    fun `crowding grows with overlap, signal and number of networks`() {
        val strong = network(2437, level = -40)
        val weak = network(2437, level = -90)
        listOf(
            Triple("nothing heard", listOf(network(2462)), ChannelCrowding.NONE_SEEN),
            Triple("one strong network", listOf(strong), ChannelCrowding.LIGHT),
            Triple("one network at full signal", listOf(network(2437, level = -30)), ChannelCrowding.LIGHT),
            Triple("two medium networks", List(2) { network(2437, level = -60) }, ChannelCrowding.MODERATE),
            Triple("three good networks", List(3) { network(2437, level = -45) }, ChannelCrowding.MODERATE),
            Triple("below the graph axis still counts as seen", listOf(network(2437, level = -99)), ChannelCrowding.LIGHT),
            Triple("two strong networks", List(2) { strong }, ChannelCrowding.MODERATE),
            Triple("three strong networks", List(3) { strong }, ChannelCrowding.HEAVY),
            Triple("three weak networks", List(3) { weak }, ChannelCrowding.LIGHT),
            Triple("three strong networks overlapping by a quarter", List(3) { network(2422, level = -40) }, ChannelCrowding.LIGHT),
        ).forEach { (name, networks, expected) ->
            val six = rate(*networks.toTypedArray()).channels.single { it.channel == 6 }
            assertEquals(expected, six.crowding, name)
        }
    }

    @Test
    fun `rarely allowed channels are not listed unless heard`() {
        assertEquals(13, rate(network(2472)).channels.last().channel)
        assertEquals(165, rate(network(5825)).channels.last().channel)
        assertEquals(1, rate(network(5955)).channels.first().channel)
    }

    @Test
    fun `hidden and same-named networks each count`() {
        val rating = rate(
            network(5180, ssid = ""),
            network(5180, ssid = ""),
            network(5180, ssid = "Mesh"),
            network(5180, ssid = "Mesh"),
        )

        assertEquals(4, rating.channels.first().networks)
    }

    @Test
    fun `there is no rating without a band or without networks on it`() {
        assertNull(ChannelRater.rate(emptyList(), WifiBand.TWO_GHZ))
        assertNull(ChannelRater.rate(listOf(network(2437)), WifiBand.FIVE_GHZ))
        assertNull(ChannelRater.rate(listOf(network(2437)), WifiBand.ALL))
    }

    @Test
    fun `other bands do not add to a rating`() {
        val rating = requireNotNull(ChannelRater.rate(listOf(network(2437), network(5180)), WifiBand.FIVE_GHZ))

        assertEquals(1, rating.channels.sumOf { it.networks })
    }

    @Test
    fun `channel runs break where the band has a gap`() {
        assertEquals("1–3, 5", channelRuns(listOf(1, 2, 3, 5), WifiBand.TWO_GHZ))
        assertEquals("36, 60–64, 100, 144, 149–153", channelRuns(listOf(36, 60, 64, 100, 144, 149, 153), WifiBand.FIVE_GHZ))
        assertEquals("", channelRuns(emptyList(), WifiBand.SIX_GHZ))
    }

    private fun rate(vararg networks: WifiNetwork): BandRating = requireNotNull(
        ChannelRater.rate(networks.toList(), ChannelCalculator.bandForFrequency(networks.first().frequency)),
    )

    private fun network(
        frequency: Int,
        width: Int = 20,
        level: Int = -45,
        ssid: String = "Home",
        centre0: Int = 0,
        centre1: Int = 0,
    ) = WifiNetwork(
        ssid = ssid,
        bssid = "aa:bb:cc:dd:ee:01",
        frequency = frequency,
        channelNumber = ChannelCalculator.frequencyToChannel(frequency),
        channelWidth = width,
        level = level,
        security = "WPA2",
        capabilities = "",
        centerFrequency0 = centre0,
        centerFrequency1 = centre1,
    )
}
