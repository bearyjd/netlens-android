package com.ventouxlabs.netlens.feature.traceroute.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class IpLiteralTest {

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
