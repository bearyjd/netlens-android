package com.ventouxlabs.netlens.feature.traceroute.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class HopGeolocatorImplTest {

    @ParameterizedTest
    @ValueSource(strings = ["8.8.8.8", "2001:4860:4860::8888"])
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
        ],
    )
    fun `names, malformed text and local addresses are never looked up`(ip: String) {
        assertEquals(false, HopGeolocatorImpl.isLookupAllowed(ip))
    }
}
