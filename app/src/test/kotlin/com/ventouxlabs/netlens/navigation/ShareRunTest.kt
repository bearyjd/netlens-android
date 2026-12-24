package com.ventouxlabs.netlens.navigation

import com.ventouxlabs.netlens.core.network.SharedHost
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShareRunTest {
    @Test
    fun `each confirmed run is bound to one entry and host`() {
        val shared = SharedHost("example.org", 8443)
        val choices = ShareRun.choices(shared.host, shared)
        assertEquals(
            mapOf("ping" to "", "dns" to "A,AAAA", "tls" to "8443", "traceroute" to "", "whois" to ""),
            choices.associate { it.tool.route to it.options },
        )
        val runs = RunRequests<Any>()
        choices.forEach { request ->
            val entry = Any()
            runs.offerShare(entry, request)
            assertNull(runs.take(Any(), shared.host))
            assertEquals(request.options, runs.take(entry, shared.host))
            assertNull(runs.take(entry, shared.host))
            runs.offerShare(entry, request)
            assertNull(runs.take(entry, "other.example"))
            assertNull(runs.take(entry, shared.host))
        }
    }

    @Test
    fun `edits must already be valid hosts and tools must support them`() {
        listOf("", "a b", "host:443", "127.1", "a\u2067b", "https://host", "[::1]", "::1%lo").forEach {
            assertTrue(ShareRun.choices(it, null).isEmpty(), it)
        }
        assertEquals(
            listOf(ShareTool.Ping, ShareTool.Tls, ShareTool.Traceroute, ShareTool.Whois),
            ShareRun.choices("2001:db8::1", null).map { it.tool },
        )
        assertEquals(listOf(ShareTool.Whois), ShareRun.choices("fe80::1", null).map { it.tool })
        assertEquals(listOf(ShareTool.Dns), ShareRun.choices("my_nas", null).map { it.tool })
        assertEquals(ShareTool.entries, ShareRun.choices("192.168.0.1", null).map { it.tool })
    }
}
