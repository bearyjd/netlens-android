package com.ventouxlabs.netlens.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HostSuggestionsTest {
    private val saved = listOf(NamedHost("NAS", "nas.local"), NamedHost("Cloudflare", "1.1.1.1"))

    private fun hosts(s: List<HostSuggestion>) = s.map { it.host }

    @Test
    fun `gateway first, then the last target, then saved targets in order`() {
        val out = orderHostSuggestions(HostSuggestionSources("192.168.1.1", "example.com", saved), current = "")
        assertEquals(listOf("192.168.1.1", "example.com", "nas.local", "1.1.1.1"), hosts(out))
        assertEquals(
            listOf(HostSuggestionKind.GATEWAY, HostSuggestionKind.LAST, HostSuggestionKind.SAVED, HostSuggestionKind.SAVED),
            out.map { it.kind },
        )
        assertEquals("NAS", out[2].name)
    }

    @Test
    fun `a host offered twice appears once under the first kind`() {
        val out = orderHostSuggestions(HostSuggestionSources("192.168.1.1", "NAS.local", saved), current = "")
        assertEquals(listOf("192.168.1.1", "NAS.local", "1.1.1.1"), hosts(out))
        assertEquals(HostSuggestionKind.LAST, out[1].kind)
    }

    @Test
    fun `the host already in the field is left out, whatever its case or padding`() {
        val out = orderHostSuggestions(HostSuggestionSources("192.168.1.1", "example.com", saved), current = " EXAMPLE.com ")
        assertEquals(listOf("192.168.1.1", "nas.local", "1.1.1.1"), hosts(out))
    }

    @Test
    fun `nothing to suggest gives nothing`() {
        assertEquals(emptyList<HostSuggestion>(), orderHostSuggestions(HostSuggestionSources(), current = ""))
    }

    @Test
    fun `the list is capped and the cap keeps the most useful first`() {
        val many = (1..10).map { NamedHost("n$it", "h$it.local") }
        val out = orderHostSuggestions(HostSuggestionSources("10.0.0.1", "last.example", many), current = "")
        assertEquals(MAX_HOST_SUGGESTIONS, out.size)
        assertEquals(listOf("10.0.0.1", "last.example", "h1.local"), hosts(out).take(3))
    }

    @Test
    fun `an empty field does not hide a blank-named source`() {
        val out = orderHostSuggestions(HostSuggestionSources(last = "example.com"), current = "")
        assertEquals(listOf("example.com"), hosts(out))
    }

    @Test
    fun `a saved target on another port is a different target and keeps its port`() {
        val tls = listOf(NamedHost("Web", "example.com", 443), NamedHost("Admin", "example.com", 8443))
        val out = orderHostSuggestions(HostSuggestionSources(saved = tls), current = "")
        assertEquals(listOf(443, 8443), out.map { it.port })
    }

    @Test
    fun `typing a host hides a suggestion with no port for it but not a saved port variant`() {
        val out = orderHostSuggestions(
            HostSuggestionSources(last = "example.com", saved = listOf(NamedHost("Admin", "example.com", 8443))),
            current = "example.com",
        )
        assertEquals(listOf(8443), out.map { it.port })
    }
}
