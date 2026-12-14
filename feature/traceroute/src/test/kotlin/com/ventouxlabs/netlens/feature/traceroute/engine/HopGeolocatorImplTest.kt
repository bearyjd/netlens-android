package com.ventouxlabs.netlens.feature.traceroute.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class HopGeolocatorImplTest {

    @ParameterizedTest
    @ValueSource(strings = ["8.8.8.8", "100.63.255.255", "100.128.0.1", "223.255.255.1", "2001:4860:4860::8888"])
    fun `a public literal address may be looked up`(ip: String) {
        assertEquals(true, HopGeolocatorImpl.isLookupAllowed(ip))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "dns.google", "localhost", "8.8.8.8:", "8.8", "134744072", "999.8.8.8",
            "8.8.8.8/../x", "8.8.8.8?x=1", "2001:db8:::1", "fe80::1%wlan0", "::ffff:dns.google",
            "10.0.0.1", "192.168.1.1", "172.16.0.1", "127.0.0.1", "169.254.1.1", "0.0.0.0",
            "::1", "::", "fe80::1", "fd00::1",
            "100.64.0.0", "100.100.100.100", "100.127.255.255", "::ffff:100.64.0.1",
            "224.0.0.1", "239.255.255.250", "ff02::1", "ff0e::1",
        ],
    )
    fun `names, malformed text and non-public addresses are never looked up`(ip: String) {
        assertEquals(false, HopGeolocatorImpl.isLookupAllowed(ip))
    }
}
