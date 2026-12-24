package com.ventouxlabs.netlens.core.network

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
    @ValueSource(strings = ["2001:db8::1", "2001:DB8:0:0:0:0:0:1", "fd00::1", "::1", "64:ff9b::203.0.113.7"])
    fun `an IPv6 address a tool can reach is a target`(text: String) {
        assertEquals(true, isIpv6Target(text))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "fe80::1", "febf::1", "fe80::1%wlan0", "2001:db8::1%wlan0", "ff02::1", "::ffff:203.0.113.7",
            "[2001:db8::1]", "2001:db8::1]:443", " 2001:db8::1", "2001:db8::1\n", "-c:1", "::1.", "::1/64",
            "203.0.113.7", "example.com", "",
        ],
    )
    fun `anything else is not an IPv6 target`(text: String) {
        assertEquals(false, isIpv6Target(text))
    }
}
