package com.ventouxlabs.netlens.widget.util

import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException

class WidgetLatencyTest {

    private val detector = FakeProbeInterceptionDetector()
    private val probed = mutableListOf<String>()

    private suspend fun measure(
        isConnected: Boolean = true,
        tcp: () -> Long = { 18L },
        ping: () -> Int? = { 14 },
    ) = measureWidgetLatency(
        isConnected = isConnected,
        detector = detector,
        tcpConnectMs = { host ->
            probed.add("tcp $host")
            tcp()
        },
        pingMs = { host ->
            probed.add("ping $host")
            ping()
        },
    )

    @Test
    fun `a VPN that answers probes leaves both readings unavailable and unmeasured`() = runTest {
        detector.intercepted = true

        assertEquals(WidgetLatency(tcpMs = -1L, pingMs = -1), measure())
        assertTrue(probed.isEmpty(), probed.toString())
        assertEquals(listOf("8.8.8.8"), detector.checkedHosts)
    }

    @Test
    fun `an honest network yields both readings from one check`() = runTest {
        assertEquals(WidgetLatency(tcpMs = 18L, pingMs = 14), measure())
        assertEquals(listOf("tcp 8.8.8.8", "ping 8.8.8.8"), probed)
        assertEquals(listOf("8.8.8.8"), detector.checkedHosts)
    }

    @Test
    fun `an offline refresh neither checks nor probes`() = runTest {
        assertEquals(WidgetLatency.UNAVAILABLE, measure(isConnected = false))
        assertTrue(probed.isEmpty(), probed.toString())
        assertTrue(detector.checkedHosts.isEmpty())
    }

    @Test
    fun `a failed connect still takes the ping reading`() = runTest {
        assertEquals(WidgetLatency(tcpMs = -1L, pingMs = 14), measure(tcp = { throw IOException("refused") }))
    }

    @Test
    fun `an unanswered ping is unavailable beside a good connect`() = runTest {
        assertEquals(WidgetLatency(tcpMs = 18L, pingMs = -1), measure(ping = { null }))
    }

    @Test
    fun `cancellation during the connect is not read as a failed measurement`() = runTest {
        assertThrows<CancellationException> { measure(tcp = { throw CancellationException("stopped") }) }
    }
}
