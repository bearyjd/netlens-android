package com.ventouxlabs.netlens.core.network

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ClipboardHostTest {
    @Test
    fun `one host with surrounding whitespace or a bracketed IPv6 address is accepted`() {
        assertEquals("example.org", HostName.fromClipboard("  example.org\n"))
        assertEquals("192.168.1.2", HostName.fromClipboard("192.168.1.2"))
        assertEquals("2001:db8::1", HostName.fromClipboard("[2001:db8::1]"))
    }

    @Test
    fun `never rewrite hostile or ambiguous clipboard text into a host`() {
        listOf(null, "", "a\nb", "a\u2066b", "a\u200Bb", "a@b", "https://host", "abc:443",
            "[example.org]", "a.".repeat(10000), "fe80::1%wlan0").forEach {
            assertNull(HostName.fromClipboard(it))
        }
    }
}
