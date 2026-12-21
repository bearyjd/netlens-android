package com.ventouxlabs.netlens.feature.diagnosis

import com.ventouxlabs.netlens.core.data.model.DnsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.PingHistoryEntry
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.TracerouteHistoryEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DiagnosisHistoryTest {
    private val trace = TracerouteHistoryEntry(
        timestamp = 4, host = "secret.example", hopCount = 2,
        hopsJson = """[{"hop":"1","ip":"192.0.2.1"},{"hop":"2","ip":"2001:db8::1"}]""",
    )

    @Test
    fun `only numeric stats and a certificate check survive history projection`() {
        val results = savedResults(
            PingHistoryEntry(timestamp = 1, host = "192.0.2.1", sentCount = 4, receivedCount = 3,
                minMs = 2f, avgMs = 3f, maxMs = 4f),
            DnsHistoryEntry(timestamp = 2, query = "private.example", recordType = "TXT",
                resultsJson = """["secret","192.0.2.44"]"""),
            TlsHistoryEntry(timestamp = 3, host = "private", issuer = "private", subject = "private",
                expiresAt = "private", protocol = "arbitrary text", isValid = false),
            trace,
        )
        assertEquals(
            SavedResults(SavedResults.Ping(1, 4, 3, 3f), SavedResults.Dns(2, 2),
                SavedResults.Tls(3, false), SavedResults.Trace(4, listOf(1, 2))),
            results,
        )
    }

    @Test
    fun `a malformed hop cannot substitute an address or invent a number`() {
        listOf("192.0.2.1", "0", "-1", "256", "1\\n2", "1\\u2067").forEach { invalid ->
            val bad = trace.copy(hopsJson = trace.hopsJson.replace("\"1\"", "\"$invalid\""))
            assertNull(savedResults(null, null, null, bad).trace?.hops, invalid)
        }
        assertNull(savedResults(null, null, null, trace.copy(hopCount = 1)).trace?.hops)
    }

    @Test
    fun `no replies omit average and malformed DNS is not zero answers`() {
        val results = savedResults(
            PingHistoryEntry(host = "test", sentCount = 4, receivedCount = 0, minMs = 0f, avgMs = 0f, maxMs = 0f),
            DnsHistoryEntry(query = "test", recordType = "A", resultsJson = "not JSON"), null, null,
        )
        assertNull(results.ping?.average)
        assertNull(results.dns?.answers)
    }
}
