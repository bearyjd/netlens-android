package com.ventouxlabs.netlens.core.network

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SharedHostTest {
    @Test
    fun `one host or local literal stays editable without resolution`() {
        listOf("router.local", "site.example.", "my_nas", "192.168.0.1", "127.0.0.1", "::1", "2001:db8::1").forEach {
            assertEquals(SharedHost(it), SharedHost.parse(" $it\n"))
        }
        assertEquals(SharedHost("::1"), SharedHost.parse("[::1]"))
    }

    @Test
    fun `only the authority and explicit port survive a web URL`() {
        assertEquals(SharedHost("site.example"), SharedHost.parse("https://site.example?next=https://other.example#@else"))
        assertEquals(SharedHost("nas.local", 8443), SharedHost.parse("HTTP://nas.local:8443/a%20b?x=y#frag"))
        assertEquals(SharedHost("fd00::2", 65535), SharedHost.parse("https://[fd00::2]:65535/path"))
        assertEquals(SharedHost("::1"), SharedHost.parse("http://[::1]/"))
    }

    @Test
    fun `refuse user info and ambiguous or invalid authorities`() {
        listOf("user@host", "user:secret@host", "@host", "host%40other", "host%2Fother",
            "host\\@other", "host:", "host:-1", "host:+1", "host:0", "host:65536", "host:443:80",
            "[host]", "[fe80::1%25wlan0]", "2001:db8::1", "127.1", "300.1.1.1", "[::1]x",
        ).forEach { assertNull(SharedHost.parse("https://$it/path"), it) }
    }

    @Test
    fun `refuse hidden characters multiple targets and non-web schemes`() {
        listOf(null, "", "   ", "file:///a", "ftp://host", "intent://host", "javascript:alert(1)",
            "//host", "site:443", "hello world", "a\nb", "https://a\nhttps://b", "a\u2067b",
            "https://a\u200Bb", "fe80::1%wlan0", "http:///path", "https://host/" + "a".repeat(4096),
            "a.".repeat(10000),
        ).forEach { assertNull(SharedHost.parse(it)) }
    }
}
