package com.ventouxlabs.netlens.navigation

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ToolQueryTest {

    @Test
    fun `only an offered run for this exact entry and host can be consumed once`() {
        val runs = RunRequests<Any>()
        val screen = Any()
        assertEquals(null, runs.take(screen, "example.com"))
        runs.offer(screen, "ping", "example.com", false)
        assertEquals(null, runs.take(Any(), "example.com"))
        assertEquals("", runs.take(screen, "example.com"))
        assertEquals(null, runs.take(screen, "example.com"))
        runs.offer(screen, "traceroute", "example.com", false)
        assertEquals(null, runs.take(screen, "other.com"))
        assertEquals(null, runs.take(screen, "example.com"))
    }

    @Test
    fun `automatic runs exclude malformed hosts and unrelated tools`() {
        val runs = RunRequests<Any>()
        val entry = Any()
        for (bad in listOf("a@b", "a\u2066b", "a:80", "-x", "1.2.3.999", "a.".repeat(10000))) {
            runs.offer(entry, "ping", bad, true)
            assertEquals(null, runs.take(entry, bad))
        }
        for (route in listOf("tls", "dns", "portscan", "lanscan", "httptester")) {
            runs.offer(entry, route, "example.com", false)
            assertEquals(null, runs.take(entry, "example.com"))
        }
        // Port Scan and Wake-on-LAN only ever open filled in, from a device, a link or History.
        for (fromHistory in listOf(false, true)) {
            for ((route, value) in listOf("portscan" to "192.168.1.20", "wol" to "AA:BB:CC:DD:EE:10", "wol" to "example.com")) {
                runs.offer(entry, route, value, fromHistory, "x")
                assertEquals(null, runs.take(entry, value), "$route $value")
            }
        }
        runs.offer(entry, "tls", "example.com", true, "8443")
        assertEquals("8443", runs.take(entry, "example.com"))
        runs.offer(entry, "dns", "example.com", true, "A,MX")
        assertEquals("A,MX", runs.take(entry, "example.com"))
    }


    @Test
    fun `host routes pass an ordinary host through untouched`() {
        listOf("ping", "traceroute", "whois", "dns", "tls", "portscan").forEach { route ->
            assertEquals("192.168.1.10", ToolQuery.sanitize(route, "192.168.1.10"))
            assertEquals("my_nas.local", ToolQuery.sanitize(route, "my_nas.local"))
        }
    }

    @Test
    fun `host routes drop a host that would escape a uri`() {
        // A LAN device names itself, so this is attacker-controlled input arriving at another
        // tool's input field. Empty means "open the tool blank", not "navigate somewhere else".
        listOf("ping", "portscan", "tls").forEach { route ->
            assertEquals("", ToolQuery.sanitize(route, "192.168.1.1@evil.example"))
            assertEquals("", ToolQuery.sanitize(route, "192.168.1.1/../x"))
            assertEquals("", ToolQuery.sanitize(route, "host?q=1"))
        }
    }

    @Test
    fun `an ipv6 host keeps its scope stripped and stays bare for a host route`() {
        assertEquals("fe80::1", ToolQuery.sanitize("ping", "fe80::1%wlan0"))
    }

    @Test
    fun `the httptester url keeps its scheme port and path`() {
        assertEquals("http://nas.local:8080", ToolQuery.sanitize("httptester", "http://nas.local:8080"))
        assertEquals("https://example.com", ToolQuery.sanitize("httptester", "https://example.com"))
        assertEquals("http://nas.local:81/status", ToolQuery.sanitize("httptester", "http://nas.local:81/status"))
        assertEquals("http://[fe80::1]:8080", ToolQuery.sanitize("httptester", "http://[fe80::1]:8080"))
    }

    @Test
    fun `the httptester url is dropped when its host or shape is wrong`() {
        listOf(
            "http://192.168.1.1@evil.example", // userinfo
            "http://nas.local:80x",            // non-numeric port
            "ftp://nas.local",                 // not a scheme this tool speaks
            "nas.local",                       // no scheme at all
            "://nas.local",                    // empty scheme
            "http://nas.local:",               // a colon with no port behind it
            "http://nas.local:99999999",       // outside the TCP range — would throw in the client
            "http://nas.local:0",              // not a connectable port
            "http://[fe80::1]evil.example",    // trailing junk after a bracketed literal
        ).forEach {
            assertEquals("", ToolQuery.sanitize("httptester", it), "$it should be dropped")
        }
    }

    @Test
    fun `a query or fragment ends the authority instead of being folded into the host`() {
        // RFC 3986: the authority ends at the first '/', '?' or '#'. Stopping only at '/' made the
        // host "nas.local?x=1", which fails validation — so a legitimate URL silently opened the
        // tool blank. Same class of silent no-op as the prefill bug this branch fixes.
        assertEquals("http://nas.local?x=1", ToolQuery.sanitize("httptester", "http://nas.local?x=1"))
        assertEquals("https://example.com#top", ToolQuery.sanitize("httptester", "https://example.com#top"))
        assertEquals(
            "http://nas.local:8080?a=b",
            ToolQuery.sanitize("httptester", "http://nas.local:8080?a=b"),
        )
    }

    @Test
    fun `an at-sign past the authority is query data, not userinfo`() {
        // Worth pinning because it looks like the attack and is not. Userinfo only exists *before*
        // the authority ends; "http://192.168.1.1?@evil.example" has host 192.168.1.1 and query
        // "@evil.example", and it is 192.168.1.1 that gets the request — under RFC 3986, WHATWG
        // and Ktor alike. Refusing it (which is what stopping the authority only at '/' did) threw
        // away a safe URL. What matters is that the *host* is still pinned to the LAN device.
        assertEquals(
            "http://192.168.1.1?@evil.example",
            ToolQuery.sanitize("httptester", "http://192.168.1.1?@evil.example"),
        )
        // The real trick — '@' inside the authority — is still refused.
        assertEquals("", ToolQuery.sanitize("httptester", "http://192.168.1.1@evil.example/x"))
    }

    @Test
    fun `routes whose query is not a host are left alone`() {
        // LAN Scan takes a CIDR and Devices takes a free-text search; vetting either as a host
        // would break them.
        assertEquals("192.168.1.0/24", ToolQuery.sanitize("lanscan", "192.168.1.0/24"))
        assertEquals("living room tv", ToolQuery.sanitize("devices", "living room tv"))
    }

    @Test
    fun `wol takes one unicast MAC in a single spelling`() {
        assertEquals("AA:BB:CC:DD:EE:10", ToolQuery.sanitize("wol", "aa:bb:cc:dd:ee:10"))
        assertEquals("AA:BB:CC:DD:EE:10", ToolQuery.sanitize("wol", "AA-BB-CC-DD-EE-10"))
        // A randomised (locally administered) address is still one device's address.
        assertEquals("02:00:5E:00:53:01", ToolQuery.sanitize("wol", "02:00:5e:00:53:01"))
    }

    @Test
    fun `wol drops anything that is not one unicast MAC`() {
        listOf(
            "",
            "00:00:00:00:00:00",
            "FF:FF:FF:FF:FF:FF",
            "01:00:5E:00:00:FB",          // IPv4 multicast
            "33:33:00:00:00:01",          // IPv6 multicast
            "AA:BB:CC:DD:EE",             // five octets
            "AA:BB:CC:DD:EE:10:20",       // seven
            "AA:BB:CC:DD:EE:1",
            "AA:BB:CC:DD:EE:1G",
            "AA:BB-CC:DD:EE:10",          // mixed separators
            "AABBCCDDEE10",
            " AA:BB:CC:DD:EE:10",
            "AA:BB:CC:DD:EE:10\n",
            "AA:BB:CC:DD:EE:\u202E10",
            "AA:BB:CC:DD:EE:\u200B10",
            "AA:BB:CC:DD:EE:\u0661\u0660", // non-ASCII digits
            "192.168.1.1",
        ).forEach {
            assertEquals("", ToolQuery.sanitize("wol", it), "<$it> should be dropped")
        }
    }

    @Test
    fun `a saved broadcast address passes only as a dotted IPv4 address`() {
        listOf("255.255.255.255", "192.168.1.255", "10.0.0.0").forEach {
            assertEquals(it, ToolQuery.sanitizeIpv4(it))
        }
        listOf(
            null, "", "192.168.1", "192.168.1.256", "192.168.1.255.1", "192.168.01.255", "nas.local", "fe80::1",
            "192.168.1.255&query=x", "192.168.1.255\n", " 192.168.1.255", "192.168.1.\u0661",
        ).forEach {
            assertEquals(null, ToolQuery.sanitizeIpv4(it), "<$it> should be dropped")
        }
    }

    @Test
    fun `a URL carrying hidden characters is dropped`() {
        for (hidden in listOf("\u202E", "\u2028", "\n", "\u200B")) {
            assertEquals("", ToolQuery.sanitize("httptester", "http://evil.example/${hidden}gpj.exe"))
        }
    }
}
