package com.ventouxlabs.netlens.feature.dns.engine

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IsValidDnsNameTest {
    @Test
    fun `ordinary names are accepted, with or without the trailing dot`() {
        assertTrue(isValidDnsName("example.com"))
        assertTrue(isValidDnsName("example.com."))
        assertTrue(isValidDnsName("a".repeat(63) + ".example"))
    }

    @Test
    fun `names the resolver would fail to parse are refused`() {
        assertFalse(isValidDnsName(""))
        assertFalse(isValidDnsName("   "))
        assertFalse(isValidDnsName("a".repeat(64) + ".example"), "a label over 63 octets")
        assertFalse(isValidDnsName("a..b"), "an empty label")
        assertFalse(isValidDnsName(List(130) { "abc" }.joinToString(".")), "over 255 octets on the wire")
    }
}
