package com.ventouxlabs.netlens.feature.traceroute.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.net.InetAddress

class IpLiteralTest {

    private val resolved = mutableListOf<String>()

    private fun parse(text: String) = parseIpLiteral(text) {
        resolved += it
        InetAddress.getByName(it)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "0.0.0.0", "203.0.113.7", "255.255.255.255", "::", "::1", "2001:db8::", "2001:db8::7",
            "1:2:3:4:5:6:7:8", "1:2:3:4:5:6:7::", "::ffff:203.0.113.7", "1:2:3:4:5:6:203.0.113.7",
        ],
    )
    fun `a literal address is parsed`(text: String) {
        assertEquals(InetAddress.getByName(text), parse(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "203.0.113.7:", "203.0.113.7::", "203.0.113", "203.0.113.07", "256.0.0.1", "dns.google",
            ":", ":::", "fe80:", "2001:db8::7:", "2001:db8:::", "1::2::3", "1:2:3:4:5:6:7",
            "1:2:3:4:5:6:7:8:9", "1:2:3:4::5:6:7:8", "12345::", "g::1", "1.2.3.4::", "::1.2.3",
            "cafe:babe.example", "",
        ],
    )
    fun `anything else never reaches the resolver`(text: String) {
        assertEquals(null, parse(text))
        assertEquals(emptyList<String>(), resolved)
    }

    @ParameterizedTest
    @ValueSource(strings = ["203.0.113.7", "192.168.1.1", "10.0.0.1", "100.64.0.1", "2001:db8::1", "fd00::1"])
    fun `a router address may be pinged`(text: String) {
        assertEquals(true, isPingable(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "127.0.0.1", "::1", "0.0.0.0", "::", "224.0.0.1", "ff02::1", "255.255.255.255",
            "::ffff:255.255.255.255", "::ffff:127.0.0.1", "169.254.1.1", "fe80::1", "febf::1", "fe80::1%wlan0",
            "example.com", "-f", "",
        ],
    )
    fun `an address that is no single device elsewhere may not be pinged`(text: String) {
        assertEquals(false, isPingable(text))
    }
}
