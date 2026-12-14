package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** Output lines follow the printf formats in AOSP's and upstream iputils' ping. */
class TracerImplParsingTest {

    private fun output(line: String) = """
        PING example.com (93.184.216.34) 56(84) bytes of data.
        $line

        --- example.com ping statistics ---
    """.trimIndent()

    private suspend fun trace(vararg lines: String): List<TracerouteHop> {
        var call = 0
        val tracer = TracerImpl { output(lines[minOf(call++, lines.lastIndex)]) }
        return tracer.trace("example.com", maxHops = 5).toList()
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "From 203.0.113.7: icmp_seq=1 Time to live exceeded         | 203.0.113.7",
            "From 203.0.113.7 icmp_seq=1 Time to live exceeded          | 203.0.113.7",
            "From edge.example.net (203.0.113.7): icmp_seq=1 Time to live exceeded | 203.0.113.7",
            "From edge.example.net (203.0.113.7) icmp_seq=1 Time to live exceeded  | 203.0.113.7",
            "From 2001:db8::7 icmp_seq=1 Time exceeded: Hop limit       | 2001:db8::7",
            "From 2001:db8::: icmp_seq=1 Time exceeded: Hop limit       | 2001:db8::",
            "From edge.example.net (2001:db8::7) icmp_seq=1 Time exceeded: Hop limit | 2001:db8::7",
        ],
    )
    fun `an intermediate hop is reported by its literal address`(line: String, ip: String) = runTest {
        val hop = trace(line).first()

        assertEquals(ip, hop.ip)
        assertEquals(false, hop.isTimeout)
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "64 bytes from 93.184.216.34: icmp_seq=1 ttl=57 time=12.3 ms                   | 93.184.216.34",
            "64 bytes from edge.example.net (93.184.216.34): icmp_seq=1 ttl=57 time=12.3 ms | 93.184.216.34",
            "64 bytes from 2001:db8::1: icmp_seq=1 ttl=57 time=12.3 ms                     | 2001:db8::1",
        ],
    )
    fun `the trace stops at the first echo reply`(line: String, ip: String) = runTest {
        val hops = trace("From 203.0.113.7: icmp_seq=1 Time to live exceeded", line)

        assertEquals(2, hops.size)
        assertEquals(ip, hops.last().ip)
        assertEquals(listOf(12.3f), hops.last().rttMs)
    }

    @Test
    fun `a source that is only a name is not reported as an address`() = runTest {
        val hop = trace("From edge.example.net icmp_seq=1 Time to live exceeded").first()

        assertEquals(null, hop.ip)
        assertEquals(true, hop.isTimeout)
    }

    @Test
    fun `ping is told not to look up names`() = runTest {
        val commands = mutableListOf<List<String>>()
        TracerImpl { commands += it; "" }.trace("example.com", maxHops = 1).toList()

        assertEquals(
            listOf("ping", "-n", "-c", "1", "-t", "1", "-W", "2", "--", "example.com"),
            commands.single(),
        )
    }
}
