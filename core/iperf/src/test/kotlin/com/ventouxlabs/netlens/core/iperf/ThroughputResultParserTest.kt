package com.ventouxlabs.netlens.core.iperf

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ThroughputResultParserTest {
    private fun raw(header: String, json: String = "") = "$header\n$json"
    private val ok = "0|0|0||2|0|0"
    private val summaries = """{"end":{"sum_sent":{"bytes":117964800,"bits_per_second":187300000.5,"seconds":5.04},
        "sum_received":{"bytes":117000000,"bits_per_second":186000000.0,"seconds":5.03}}}"""

    @Test
    fun `an upload reports the sent summary`() {
        val outcome = ThroughputResultParser.parse(raw(ok, summaries), ThroughputDirection.UPLOAD)
        assertEquals(ThroughputOutcome.Completed(117964800L, 187300000.5, 5.04), outcome)
    }

    @Test
    fun `a download reports the received summary`() {
        val outcome = ThroughputResultParser.parse(raw(ok, summaries), ThroughputDirection.DOWNLOAD)
        assertEquals(ThroughputOutcome.Completed(117000000L, 186000000.0, 5.03), outcome)
    }

    @Test
    fun `a cancelled run is cancelled even when libiperf reports an error`() {
        val outcome = ThroughputResultParser.parse(raw("-1|1|111|Broken pipe|2|0|1"), ThroughputDirection.UPLOAD)
        assertEquals(ThroughputOutcome.Cancelled, outcome)
    }

    @Test
    fun `a failed run carries errno and the local error text`() {
        val outcome = ThroughputResultParser.parse(raw("-1|0|103|Connection refused|1|0|0"), ThroughputDirection.UPLOAD)
        assertEquals(ThroughputOutcome.Failed(103, "Connection refused"), outcome)
    }

    @Test
    fun `malformed headers fail without throwing`() {
        for (bad in listOf("", "garbage", "0|0|0", "x|0|0||0|0|0")) {
            assertTrue(ThroughputResultParser.parse(raw(bad), ThroughputDirection.UPLOAD) is ThroughputOutcome.Failed, bad)
        }
    }

    @Test
    fun `missing, hostile or invalid summaries fail without throwing`() {
        val cases = listOf(
            "", "not json", "[]", "{}", """{"end":{}}""", """{"end":{"sum_sent":{}}}""",
            """{"end":{"sum_sent":{"bytes":-1,"bits_per_second":1.0,"seconds":1.0}}}""",
            """{"end":{"sum_sent":{"bytes":1,"bits_per_second":-5.0,"seconds":1.0}}}""",
            """{"end":{"sum_sent":{"bytes":"1","bits_per_second":"x","seconds":null}}}""",
            """{"end":{"sum_sent":{"bytes":1,"bits_per_second":1e999,"seconds":1.0}}}""",
        )
        for (json in cases) {
            val outcome = ThroughputResultParser.parse(raw(ok, json), ThroughputDirection.UPLOAD)
            assertTrue(outcome is ThroughputOutcome.Failed, json)
        }
    }

    @Test
    fun `an oversized result is rejected`() {
        val huge = raw(ok, "x".repeat(1_100_000))
        assertTrue(ThroughputResultParser.parse(huge, ThroughputDirection.UPLOAD) is ThroughputOutcome.Failed)
    }
}
