package com.ventouxlabs.netlens.feature.tls

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TlsWhoisTargetTest {

    @Test
    fun `WHOIS is given a fully qualified name without its trailing dot`() {
        assertEquals("example.com", whoisTarget("example.com."))
        assertEquals("example.com", whoisTarget(" example.com. "))
        assertEquals("example.com", whoisTarget("example.com"))
    }
}
