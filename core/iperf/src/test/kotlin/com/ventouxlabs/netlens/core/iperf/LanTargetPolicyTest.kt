package com.ventouxlabs.netlens.core.iperf

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class LanTargetPolicyTest {
    private fun ip(text: String) = LanTargetPolicy.parseIpv4(text)!!
    private val wifi = LanNetworkState(listOf(LinkSubnet(ip("192.168.1.245"), 24)), defaultNetworkIsVpn = false)

    private fun decide(
        host: String,
        port: Int = 5201,
        seconds: Int = 5,
        network: LanNetworkState = wifi,
    ) = LanTargetPolicy.decide(ThroughputRequest(host, port, seconds, ThroughputDirection.UPLOAD), network)

    private fun refused(reason: RefusalReason) = PolicyDecision.Refused(reason)

    @Test
    fun `allows a host on the directly connected private subnet`() {
        assertEquals(PolicyDecision.Allowed(ip("192.168.1.50")), decide("192.168.1.50"))
    }

    @Test
    fun `allows each private range when the Wi-Fi link is in it`() {
        for ((own, target, prefix) in listOf(
            Triple("10.1.2.3", "10.1.2.9", 16),
            Triple("172.16.5.5", "172.16.5.6", 24),
            Triple("172.31.0.2", "172.31.0.3", 24),
        )) {
            val net = LanNetworkState(listOf(LinkSubnet(ip(own), prefix)), false)
            assertEquals(PolicyDecision.Allowed(ip(target)), decide(target, network = net))
        }
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "", " ", "localhost", "example.com", "192.168.1", "192.168.1.1.1", "192.168.1.256", "192.168.1.-1",
            "192.168.1.+1", "192.168.01.50", "192.168.1.050", "0xc0.168.1.50", "3232235826", "192.168.1.50 ",
            " 192.168.1.50", "192.168.1.50\n", "192.168.1.50\u0000", "192.168.1.50:5201", "192.168.1.5a",
            "192.168..50", "::ffff:192.168.1.50", "fe80::1", "192。168。1。50", "１９２.168.1.50",
        ],
    )
    fun `refuses text that is not a canonical dotted IPv4 address`(host: String) {
        assertEquals(refused(RefusalReason.INVALID_ADDRESS), decide(host))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "8.8.8.8", "127.0.0.1", "0.0.0.0", "255.255.255.255", "224.0.0.251", "169.254.1.1", "100.65.15.32",
            "100.64.0.1", "172.15.0.1", "172.32.0.1", "192.167.1.1", "192.169.1.1", "11.0.0.1",
        ],
    )
    fun `refuses addresses outside the three private ranges`(host: String) {
        assertEquals(refused(RefusalReason.NOT_PRIVATE_ADDRESS), decide(host))
    }

    @Test
    fun `refuses a private address that is not on the Wi-Fi subnet`() {
        assertEquals(refused(RefusalReason.NOT_ON_WIFI_SUBNET), decide("10.9.9.9"))
        assertEquals(refused(RefusalReason.NOT_ON_WIFI_SUBNET), decide("192.168.2.50"))
        assertEquals(refused(RefusalReason.NOT_ON_WIFI_SUBNET), decide("192.168.0.50"))
    }

    @Test
    fun `refuses the network, broadcast and own addresses`() {
        assertEquals(refused(RefusalReason.NOT_A_HOST_ADDRESS), decide("192.168.1.0"))
        assertEquals(refused(RefusalReason.NOT_A_HOST_ADDRESS), decide("192.168.1.255"))
        assertEquals(refused(RefusalReason.NOT_A_HOST_ADDRESS), decide("192.168.1.245"))
    }

    @Test
    fun `refuses tiny point-to-point subnets`() {
        val net = LanNetworkState(listOf(LinkSubnet(ip("192.168.1.245"), 31)), false)
        assertEquals(refused(RefusalReason.NOT_A_HOST_ADDRESS), decide("192.168.1.244", network = net))
    }

    @Test
    fun `refuses while a VPN is the default network even for an on-subnet host`() {
        assertEquals(refused(RefusalReason.VPN_ACTIVE), decide("192.168.1.50", network = wifi.copy(defaultNetworkIsVpn = true)))
    }

    @Test
    fun `refuses without a Wi-Fi network`() {
        assertEquals(refused(RefusalReason.NO_WIFI_NETWORK), decide("192.168.1.50", network = wifi.copy(wifiSubnets = emptyList())))
    }

    @Test
    fun `a malformed address is reported before the network state`() {
        val net = LanNetworkState(emptyList(), defaultNetworkIsVpn = true)
        assertEquals(refused(RefusalReason.INVALID_ADDRESS), decide("example.com", network = net))
        assertEquals(refused(RefusalReason.NOT_PRIVATE_ADDRESS), decide("8.8.8.8", network = net))
    }

    @Test
    fun `validates port and duration`() {
        assertEquals(refused(RefusalReason.INVALID_PORT), decide("192.168.1.50", port = 0))
        assertEquals(refused(RefusalReason.INVALID_PORT), decide("192.168.1.50", port = 65536))
        assertEquals(PolicyDecision.Allowed(ip("192.168.1.50")), decide("192.168.1.50", port = 65535))
        assertEquals(refused(RefusalReason.INVALID_DURATION), decide("192.168.1.50", seconds = 0))
        assertEquals(refused(RefusalReason.INVALID_DURATION), decide("192.168.1.50", seconds = LanTargetPolicy.MAX_SECONDS + 1))
        assertEquals(PolicyDecision.Allowed(ip("192.168.1.50")), decide("192.168.1.50", seconds = LanTargetPolicy.MAX_SECONDS))
    }

    @Test
    fun `matches any one of several Wi-Fi subnets`() {
        val net = LanNetworkState(listOf(LinkSubnet(ip("10.0.0.2"), 24), LinkSubnet(ip("192.168.1.245"), 24)), false)
        assertEquals(PolicyDecision.Allowed(ip("192.168.1.9")), decide("192.168.1.9", network = net))
        assertEquals(PolicyDecision.Allowed(ip("10.0.0.9")), decide("10.0.0.9", network = net))
    }

    @Test
    fun `an invalid prefix length never matches`() {
        val net = LanNetworkState(listOf(LinkSubnet(ip("192.168.1.245"), 0)), false)
        assertEquals(refused(RefusalReason.NOT_ON_WIFI_SUBNET), decide("192.168.1.50", network = net))
    }

    @Test
    fun `parseIpv4 returns null for garbage and packs octets for a valid address`() {
        assertNull(LanTargetPolicy.parseIpv4("1.2.3"))
        assertEquals(0xC0A80132.toInt(), LanTargetPolicy.parseIpv4("192.168.1.50"))
    }
}
