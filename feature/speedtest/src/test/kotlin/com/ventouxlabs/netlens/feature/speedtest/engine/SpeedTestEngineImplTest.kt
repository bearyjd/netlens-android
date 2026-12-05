package com.ventouxlabs.netlens.feature.speedtest.engine

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class SpeedTestEngineImplTest {

    @Test
    fun `throughputMbps converts bytes and elapsed to Mbps`() {
        // 25 MB in 1000 ms == 200 Mbps.
        assertEquals(200f, SpeedTestEngineImpl.throughputMbps(25_000_000L, 1_000L))
        // Guard against divide-by-zero before any time has elapsed.
        assertEquals(0f, SpeedTestEngineImpl.throughputMbps(1_000L, 0L))
    }

    @Test
    fun `download aggregates bytes across four parallel streams`() = runTest {
        // Deterministic byte source (no Ktor): each of the 4 streams contributes `perStream`
        // bytes on the virtual scheduler, so the aggregate is exact regardless of host load.
        val perStream = 1_000_000L
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            timeSource = { testScheduler.currentTime },
            downloadStreamOverride = { counter, markFirstByte ->
                markFirstByte()
                counter.addAndGet(perStream)
            },
        )

        val items = impl.measureDownload().toList()

        assertTrue(items.isNotEmpty(), "expected at least one progress emission")
        // Four streams, each serving `perStream` bytes, aggregate into the final byte count.
        assertEquals(4L * perStream, items.last().bytesTransferred)
    }

    @Test
    fun `final download speed excludes warm-up bytes and time`() = runTest {
        // Each stream trickles a little during the warm-up window, then bursts once warm-up is
        // over. The steady-state figure must reflect the post-warm-up burst, so it is strictly
        // faster than the naive since-first-byte average that folds the slow ramp back in.
        val warmBytes = 100_000L
        val fastBytes = 2_000_000L
        // Each stream trickles `warmBytes` at once, waits past the warm-up boundary, then bursts
        // `fastBytes`. Runs entirely on the virtual scheduler, so the warm-up split is exact.
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            timeSource = { testScheduler.currentTime },
            downloadStreamOverride = { counter, markFirstByte ->
                markFirstByte()
                counter.addAndGet(warmBytes)
                delay(2_000L) // cross the 1_500 ms warm-up boundary
                counter.addAndGet(fastBytes)
            },
        )

        val items = impl.measureDownload().toList()
        val finalItem = items.last()

        assertEquals(4L * (warmBytes + fastBytes), finalItem.bytesTransferred)
        val naiveCumulative =
            SpeedTestEngineImpl.throughputMbps(finalItem.bytesTransferred, finalItem.elapsedMs)
        assertTrue(finalItem.speedMbps > 0f, "steady-state speed should be positive")
        assertTrue(
            finalItem.speedMbps > naiveCumulative,
            "steady-state speed (${finalItem.speedMbps}) should exceed the warm-up-inclusive " +
                "average ($naiveCumulative) because the slow ramp is discarded",
        )
    }

    @Test
    fun `final download speed is non-zero when the transfer completes right after warm-up`() = runTest {
        // Reproduces the on-device "download reads 0 at the end" bug: on a fast link the whole
        // download can arrive during the warm-up window, then the streams sit idle until they
        // close just after the warm-up boundary. That leaves the post-warm-up steady slice empty
        // (total == warmupBytes), so the steady-state figure alone would report 0 Mbps even though
        // data clearly transferred. The final value must fall back to the cumulative rate.
        val allBytes = 3_000_000L
        // All bytes land during warm-up, then each stream idles past the boundary and closes with
        // nothing more — the steady-state slice is empty, exercising the cumulative fallback.
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            timeSource = { testScheduler.currentTime },
            downloadStreamOverride = { counter, markFirstByte ->
                markFirstByte()
                counter.addAndGet(allBytes) // all bytes land during warm-up
                delay(2_000L) // idle past the 1_500 ms warm-up boundary, no further bytes
            },
        )

        val finalItem = impl.measureDownload().toList().last()

        assertEquals(4L * allBytes, finalItem.bytesTransferred)
        assertTrue(
            finalItem.speedMbps > 0f,
            "final speed must not be 0 when ${finalItem.bytesTransferred} bytes transferred " +
                "(steady-state slice was empty; expected cumulative fallback)",
        )
    }

    @Test
    fun `download surfaces a non-2xx response as an error instead of silently reading zero`() = runTest {
        // Regression for the on-device bug: Cloudflare's /__down returns 403 + a ~1-byte body for
        // an over-cap `bytes` param. The old loop counted that 1-byte error body and reported ~0
        // Mbps. A non-2xx must now fail the stream so an endpoint break is loud, not a silent zero.
        val engine = MockEngine { respondError(HttpStatusCode.Forbidden) }
        val impl = SpeedTestEngineImpl(
            engine = engine,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            timeSource = { testScheduler.currentTime },
        )

        val error = runCatching { impl.measureDownload().toList() }.exceptionOrNull()

        assertNotNull(error, "all streams getting 403 must propagate an error, not emit ~0 Mbps")
    }

    @Test
    fun `one failing stream does not fail the flow`() = runTest {
        val perStream = 1_000_000L
        val calls = AtomicInteger(0)
        // First stream to run throws; the SupervisorJob must keep the other three aggregating.
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            timeSource = { testScheduler.currentTime },
            downloadStreamOverride = { counter, markFirstByte ->
                if (calls.getAndIncrement() == 0) throw IOException("one stream down")
                markFirstByte()
                counter.addAndGet(perStream)
            },
        )

        val items = impl.measureDownload().toList()

        assertTrue(items.isNotEmpty(), "flow should still produce data with 3 of 4 streams alive")
        // The three surviving streams still aggregate; the dead one contributes nothing.
        assertEquals(3L * perStream, items.last().bytesTransferred)
    }

    @Test
    fun `all streams failing before warm-up propagates the error`() = runTest {
        val engine = MockEngine { throw IOException("everything is down") }
        val impl = SpeedTestEngineImpl(
            engine = engine,
            ioDispatcher = StandardTestDispatcher(testScheduler),
            timeSource = { testScheduler.currentTime },
        )

        val error = runCatching { impl.measureDownload().toList() }.exceptionOrNull()

        assertNotNull(error, "flow must propagate when every stream fails before warm-up")
        assertTrue(error is IOException, "propagated error should be the seeded IOException, not a substitute")
        assertEquals("everything is down", error?.message)
    }

    @Test
    fun `upload body counts bytes as written before any response`() = runTest {
        // Exercises the exact production egress-counting path (writeUploadBody) against a channel
        // that is never read to completion and never produces an HTTP response. Bytes are counted
        // purely from being written, which is the fix's core invariant. A full multi-stream upload
        // over Ktor requires a server that drains the chunked body, so it needs on-device
        // verification; this covers the counting/first-byte logic honestly.
        val counter = AtomicLong(0L)
        var firstByteMarked = false
        val chunk = ByteArray(1_024)
        val sink = ByteChannel(autoFlush = true)

        val writer = launch(UnconfinedTestDispatcher(testScheduler)) {
            SpeedTestEngineImpl.writeUploadBody(sink, counter, { firstByteMarked = true }, chunk)
        }
        runCurrent()

        // The writer fills the channel buffer and suspends; every chunk it managed to write is
        // already counted, with no reader and no response involved.
        assertTrue(counter.get() > 0L, "bytes should be counted as they are written")
        assertTrue(firstByteMarked, "first written byte should mark the start of the transfer")

        writer.cancel()
    }

    @Test
    fun `measureLatency discards the first sample and returns the median of the rest`() = runTest {
        // 6 samples requested (LATENCY_SAMPLES + 1 = 5 + 1). Sample 0 is always discarded
        // regardless of its value, so a wildly different first value must not affect the result.
        val values = listOf(9_999L, 30L, 10L, 20L, 40L, 15L)
        val calls = AtomicInteger(0)
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            connectProbe = { values[calls.getAndIncrement()] },
            resolveAddresses = { listOf(InetAddress.getLoopbackAddress()) },
        )

        // Remaining after discarding index 0: [30, 10, 20, 40, 15] -> sorted [10, 15, 20, 30, 40].
        assertEquals(20L, impl.measureLatency())
    }

    @Test
    fun `measureLatency skips failed connects and medians the survivors`() = runTest {
        val calls = AtomicInteger(0)
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            connectProbe = { address ->
                when (calls.getAndIncrement()) {
                    0 -> throw IOException("cold warm-up sample fails too, still discarded")
                    1 -> throw IOException("dropped connection")
                    2 -> 10L
                    3 -> 20L
                    4 -> 30L
                    else -> 40L
                }
            },
            resolveAddresses = { listOf(InetAddress.getLoopbackAddress()) },
        )

        // Attempt 0 discarded regardless; attempt 1 failed and is skipped; survivors [10, 20, 30, 40]
        // sorted, median at index size/2=2 -> 30.
        assertEquals(30L, impl.measureLatency())
    }

    @Test
    fun `measureLatency connects to the advertised latency host`() = runTest {
        val resolved = mutableListOf<String>()
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            connectProbe = { 10L },
            resolveAddresses = {
                resolved.add(it)
                listOf(InetAddress.getLoopbackAddress())
            },
        )

        impl.measureLatency()

        assertEquals(listOf(SpeedTestEngine.LATENCY_HOST), resolved)
    }

    @Test
    fun `measureLatency throws IOException when every post-warmup connect fails`() = runTest {
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            connectProbe = { throw IOException("connect refused") },
            resolveAddresses = { listOf(InetAddress.getLoopbackAddress()) },
        )

        val error = runCatching { impl.measureLatency() }.exceptionOrNull()

        assertTrue(error is IOException, "should propagate an IOException when every sample fails")
    }

    @Test
    fun `measureLatency falls back to a second address when the first family fails`() = runTest {
        // Simulates a v6 primary that never connects and a v4 fallback that does. Every sample must
        // try v6 first (and fail), then succeed on v4, so the median is the v4 RTT.
        val v6 = InetSocketAddress(InetAddress.getByName("::1"), 443)
        val v4 = InetSocketAddress(InetAddress.getByName("127.0.0.1"), 443)
        val v6Attempts = AtomicInteger(0)
        val impl = SpeedTestEngineImpl(
            engine = MockEngine { respond(content = "") },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            connectProbe = { address ->
                when (address.address) {
                    v6.address -> { v6Attempts.incrementAndGet(); throw IOException("v6 unreachable") }
                    else -> 25L
                }
            },
            resolveAddresses = { listOf(v6.address, v4.address) },
        )

        assertEquals(25L, impl.measureLatency())
        // 6 samples requested, each exhausts the failing v6 primary before falling back to v4.
        assertEquals(6, v6Attempts.get())
    }
}
