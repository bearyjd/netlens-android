package com.ventouxlabs.netlens.feature.traceroute.engine

import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException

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

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "From 203.0.113.7: icmp_seq=1 Destination Net Unreachable        | 203.0.113.7",
            "From 203.0.113.7 icmp_seq=1 Destination Host Unreachable        | 203.0.113.7",
            "From 203.0.113.7: icmp_seq=1 Packet filtered                    | 203.0.113.7",
            "From 203.0.113.7 icmp_seq=1 Destination Port Unreachable        | 203.0.113.7",
            "From 203.0.113.7 icmp_seq=1 Destination Protocol Unreachable    | 203.0.113.7",
            "From 203.0.113.7: icmp_seq=1 Destination Host Prohibited        | 203.0.113.7",
            "From 2001:db8::7 icmp_seq=1 Destination unreachable: No route   | 2001:db8::7",
        ],
    )
    fun `an unreachable reply reports its sender and ends the trace`(line: String, ip: String) = runTest {
        val hops = trace("From 198.51.100.1: icmp_seq=1 Time to live exceeded", line)

        assertEquals(2, hops.size)
        assertEquals(ip, hops.last().ip)
        assertEquals(true, hops.last().isUnreachable)
        assertEquals(false, hops.last().isTimeout)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "ping: unknown host nonexistent.invalid",
            "ping: nonexistent.invalid: No address associated with hostname",
            "connect: Network is unreachable",
            "",
        ],
    )
    fun `output without ping's header fails the trace at once`(printed: String) = runTest {
        var calls = 0
        val tracer = TracerImpl { calls++; printed }

        val failure = runCatching { tracer.trace("nonexistent.invalid").toList() }.exceptionOrNull()

        assertEquals(true, failure is PingFailedException)
        assertEquals(1, calls)
    }

    @ParameterizedTest
    @ValueSource(strings = ["Message too long", "Operation not permitted", "Network is unreachable"])
    fun `a probe ping could not send fails the trace`(reason: String) = runTest {
        var calls = 0
        val tracer = TracerImpl { calls++; output("ping: sendmsg: $reason") }

        val failure = runCatching { tracer.trace("example.com").toList() }.exceptionOrNull()

        assertEquals(true, failure is PingFailedException)
        assertEquals(1, calls)
    }

    @Test
    fun `a probe lost after the first hop is a timeout and the trace goes on`() = runTest {
        val hops = trace(
            "From 198.51.100.1: icmp_seq=1 Time to live exceeded",
            "ping: sendmsg: Network is unreachable",
        )

        assertEquals(5, hops.size)
        assertEquals(true, hops[1].isTimeout)
    }

    @Test
    fun `a silent hop is a timeout and the trace goes on`() = runTest {
        val hops = trace("")

        assertEquals(5, hops.size)
        assertEquals(true, hops.all { it.isTimeout })
    }

    @Test
    fun `only an echo reply counts as an answered ping`() = runTest {
        val commands = mutableListOf<List<String>>()
        val answered = TracerImpl {
            commands += it
            output("64 bytes from 198.51.100.254: icmp_seq=1 ttl=64 time=3012 ms")
        }
        val refused = TracerImpl { output("From 203.0.113.7: icmp_seq=1 Destination Net Unreachable") }

        assertEquals(true, answered.replies("198.51.100.254"))
        assertEquals(false, refused.replies("198.51.100.254"))
        assertEquals(false, TracerImpl { throw IOException("no ping") }.replies("198.51.100.254"))
        assertEquals(listOf("ping", "-n", "-c", "1", "-W", "5", "--", "198.51.100.254"), commands.single())
    }

    @Test
    fun `ping is told not to look up names`() = runTest {
        val commands = mutableListOf<List<String>>()
        TracerImpl { commands += it; output("") }.trace("example.com", maxHops = 1).toList()

        assertEquals(
            listOf("ping", "-n", "-c", "1", "-t", "1", "-W", "2", "--", "example.com"),
            commands.single(),
        )
    }

    @Test
    fun `a round trip is the time of the echo reply`() = runTest {
        val commands = mutableListOf<List<String>>()
        val tracer = TracerImpl {
            commands.add(it)
            output("64 bytes from 203.0.113.7: icmp_seq=1 ttl=57 time=12.5 ms")
        }

        assertEquals(12.5f, tracer.roundTrip("203.0.113.7"))
        assertEquals(listOf("ping", "-n", "-c", "1", "-W", "2", "--", "203.0.113.7"), commands.single())
    }

    @Test
    fun `no echo reply is no round trip`() = runTest {
        val tracer = TracerImpl { output("") }

        assertNull(tracer.roundTrip("203.0.113.7"))
    }

    @Test
    fun `a failing ping is no round trip`() = runTest {
        val tracer = TracerImpl { throw IOException("no process") }

        assertNull(tracer.roundTrip("203.0.113.7"))
    }

    @Test
    fun `only an address literal is ever pinged for statistics`() = runTest {
        var calls = 0
        val tracer = TracerImpl { calls++; output("64 bytes from 203.0.113.7: icmp_seq=1 ttl=57 time=1.0 ms") }

        listOf("router.example.net", "-c", "203.0.113.7; id", "203.0.113.7 -s 9", "").forEach {
            assertNull(tracer.roundTrip(it), it)
        }
        assertEquals(0, calls)
        assertEquals(1.0f, tracer.roundTrip("2001:db8::7"))
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "PING example.com (93.184.216.34) 56(84) bytes of data.  | 93.184.216.34",
            "PING 93.184.216.34 (93.184.216.34) 56(84) bytes of data. | 93.184.216.34",
            "PING example.com(2001:db8::1) 56 data bytes              | 2001:db8::1",
            "PING example.com (2001:db8::1) 56 data bytes             | 2001:db8::1",
            "PING nas.local(fe80::1%wlan0) 56 data bytes              | fe80::1",
            "PING example.com(edge.example.net) 56 data bytes         |",
        ],
    )
    fun `a hop keeps the address its probe was sent to`(header: String, ip: String?) = runTest {
        val hop = TracerImpl { "$header\n" }.trace("example.com", maxHops = 1).toList().single()

        assertEquals(ip, hop.probedIp)
        assertEquals(true, hop.isTimeout)
    }

    @Test
    fun `a repeated probe is one ping with the hop's limit`() = runTest {
        val commands = mutableListOf<List<String>>()
        val tracer = TracerImpl {
            commands += it
            output("From 203.0.113.7: icmp_seq=1 Time to live exceeded")
        }

        assertEquals(TtlAnswer("203.0.113.7", arrived = false), tracer.probe("93.184.216.34", ttl = 4))
        assertEquals(
            listOf("ping", "-n", "-c", "1", "-t", "4", "-W", "2", "--", "93.184.216.34"),
            commands.single(),
        )
    }

    @Test
    fun `a repeated probe tells arrival from silence and from an unreachable destination`() = runTest {
        suspend fun answer(line: String) = TracerImpl { output(line) }.probe("93.184.216.34", ttl = 4)

        assertEquals(
            TtlAnswer("93.184.216.34", arrived = true),
            answer("64 bytes from 93.184.216.34: icmp_seq=1 ttl=57 time=12.3 ms"),
        )
        assertNull(answer(""))
        // Its sender can be any router on the way, or the phone itself.
        assertNull(answer("From 203.0.113.7: icmp_seq=1 Destination Host Unreachable"))
        assertNull(TracerImpl { throw IOException("no process") }.probe("93.184.216.34", ttl = 4))
    }
}
