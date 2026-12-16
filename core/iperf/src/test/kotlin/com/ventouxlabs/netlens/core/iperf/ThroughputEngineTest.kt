package com.ventouxlabs.netlens.core.iperf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ThroughputEngineTest {
    private val wifi = LanSnapshot(
        LanNetworkState(listOf(LinkSubnet(LanTargetPolicy.parseIpv4("192.168.1.245")!!, 24)), false),
        wifiNetworkHandle = 4242L,
    )
    private val request = ThroughputRequest("192.168.1.50", 5201, 5, ThroughputDirection.UPLOAD)
    private val okRaw = "0|0|0||2|0|0\n" +
        """{"end":{"sum_sent":{"bytes":1000,"bits_per_second":8000.0,"seconds":1.0}}}"""

    /** A native session that blocks in run() until cancel() is called, like a stalled stream. */
    private class BlockingNative : IperfNative {
        override val isAvailable = true
        val started = CountDownLatch(1)
        val cancels = AtomicInteger()
        private val released = CountDownLatch(1)
        @Volatile var lastHandle = -1L
        @Volatile var returned = false

        override fun run(host: String, port: Int, seconds: Int, reverse: Boolean, netHandle: Long, connectTimeoutMs: Int): String {
            lastHandle = netHandle
            started.countDown()
            released.await()
            returned = true
            return "-1|1|111|Broken pipe|2|0|1\n"
        }

        override fun cancel() {
            cancels.incrementAndGet()
            released.countDown()
        }
    }

    private class FixedNative(private val raw: String, override val isAvailable: Boolean = true) : IperfNative {
        var runs = 0
        var lastHandle = -1L
        var lastReverse = false
        override fun run(host: String, port: Int, seconds: Int, reverse: Boolean, netHandle: Long, connectTimeoutMs: Int): String {
            runs++
            lastHandle = netHandle
            lastReverse = reverse
            return raw
        }
        override fun cancel() = Unit
    }

    @Test
    fun `a refused request never reaches the native session`() = runBlocking {
        val native = FixedNative(okRaw)
        val vpn = LanSnapshot(wifi.state.copy(defaultNetworkIsVpn = true), wifi.wifiNetworkHandle)
        val result = ThroughputEngine({ vpn }, native, Dispatchers.IO).measure(request)
        assertEquals(ThroughputResult.Refused(RefusalReason.VPN_ACTIVE), result)
        assertEquals(0, native.runs)
    }

    @Test
    fun `an allowed run passes the Wi-Fi handle and direction to the native session`() = runBlocking {
        val native = FixedNative(okRaw)
        val result = ThroughputEngine({ wifi }, native, Dispatchers.IO).measure(request.copy(direction = ThroughputDirection.DOWNLOAD))
        assertEquals(4242L, native.lastHandle)
        assertTrue(native.lastReverse)
        // A download reads the received summary, which the fixture does not contain.
        assertTrue((result as ThroughputResult.Finished).outcome is ThroughputOutcome.Failed)
    }

    @Test
    fun `a completed upload is parsed into a typed outcome`() = runBlocking {
        val result = ThroughputEngine({ wifi }, FixedNative(okRaw), Dispatchers.IO).measure(request)
        assertEquals(ThroughputResult.Finished(ThroughputOutcome.Completed(1000, 8000.0, 1.0)), result)
    }

    @Test
    fun `cancelling the caller cancels the native run and waits for it to return`() = runBlocking {
        val native = BlockingNative()
        val engine = ThroughputEngine({ wifi }, native, Dispatchers.IO)
        val job = launch(Dispatchers.Default) { engine.measure(request) }
        assertTrue(native.started.await(5, TimeUnit.SECONDS))

        job.cancel()
        withTimeout(5_000) { job.join() }

        assertTrue(job.isCancelled)
        assertTrue(native.cancels.get() >= 1)
        assertTrue(native.returned, "cancel must not return before the native session has unwound")
    }

    @Test
    fun `a second test while one runs is Busy and does not start a second session`() = runBlocking {
        val native = BlockingNative()
        val engine = ThroughputEngine({ wifi }, native, Dispatchers.IO)
        val first = async(Dispatchers.Default) { engine.measure(request) }
        assertTrue(native.started.await(5, TimeUnit.SECONDS))

        assertEquals(ThroughputResult.Busy, engine.measure(request))

        first.cancel()
        withTimeout(5_000) { first.join() }
    }

    @Test
    fun `the engine accepts a new test after a cancelled one`() = runBlocking {
        val native = BlockingNative()
        val engine = ThroughputEngine({ wifi }, native, Dispatchers.IO)
        val job = launch(Dispatchers.Default) { engine.measure(request) }
        assertTrue(native.started.await(5, TimeUnit.SECONDS))
        job.cancel()
        withTimeout(5_000) { job.join() }

        // The same instance, with a request the policy allows: a refusal would not reach the guard.
        // BlockingNative stays released after its cancel, so this run returns at once.
        assertTrue(engine.measure(request) is ThroughputResult.Finished)
    }

    @Test
    fun `a native session that throws does not leave the engine Busy`() = runBlocking {
        val native = object : IperfNative {
            override val isAvailable = true
            var runs = 0
            override fun run(host: String, port: Int, seconds: Int, reverse: Boolean, netHandle: Long, connectTimeoutMs: Int): String {
                if (runs++ == 0) throw IllegalStateException("native failure")
                return okRaw
            }
            override fun cancel() = Unit
        }
        val engine = ThroughputEngine({ wifi }, native, Dispatchers.IO)

        assertThrows(IllegalStateException::class.java) { runBlocking { engine.measure(request) } }

        assertTrue(engine.measure(request) is ThroughputResult.Finished)
    }

    @Test
    fun `a cancel that races ahead of the native start is repeated until the run ends`() = runBlocking {
        // The native session ignores the first cancel, as if it reset its flag at start.
        val cancels = AtomicInteger()
        val release = CountDownLatch(1)
        val native = object : IperfNative {
            override val isAvailable = true
            override fun run(host: String, port: Int, seconds: Int, reverse: Boolean, netHandle: Long, connectTimeoutMs: Int): String {
                release.await()
                return "-1|1|111|x|0|0|0\n"
            }
            override fun cancel() {
                if (cancels.incrementAndGet() >= 3) release.countDown()
            }
        }
        val job = launch(Dispatchers.Default) { ThroughputEngine({ wifi }, native, Dispatchers.IO).measure(request) }
        delay(100)
        job.cancel()
        withTimeout(5_000) { job.join() }
        assertTrue(cancels.get() >= 3)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `an unavailable native library reports Unsupported and never runs`() = runBlocking {
        val native = FixedNative(okRaw, isAvailable = false)
        val engine = ThroughputEngine({ wifi }, native, Dispatchers.IO)
        assertFalse(engine.isSupported)
        assertEquals(ThroughputResult.Unsupported, engine.measure(request))
        assertEquals(0, native.runs)
    }
}
