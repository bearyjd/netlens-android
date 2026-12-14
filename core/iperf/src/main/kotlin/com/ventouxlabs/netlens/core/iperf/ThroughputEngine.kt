package com.ventouxlabs.netlens.core.iperf

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/** What the policy and the native socket routing need to know about the device right now. */
data class LanSnapshot(
    val state: LanNetworkState,
    /** `Network.getNetworkHandle()` of the Wi-Fi network sockets are bound to; 0 when there is none. */
    val wifiNetworkHandle: Long,
)

fun interface LanNetworkSource {
    fun snapshot(): LanSnapshot
}

/** The native session. Implementations must be safe to cancel from a different thread than run. */
internal interface IperfNative {
    val isAvailable: Boolean
    fun run(host: String, port: Int, seconds: Int, reverse: Boolean, netHandle: Long, connectTimeoutMs: Int): String
    fun cancel()
}

internal object RealIperfNative : IperfNative {
    override val isAvailable: Boolean get() = NativeIperf.isAvailable

    override fun run(host: String, port: Int, seconds: Int, reverse: Boolean, netHandle: Long, connectTimeoutMs: Int) =
        NativeIperf.run(host, port, seconds, reverse, netHandle, connectTimeoutMs)

    override fun cancel() = NativeIperf.cancel()
}

sealed interface ThroughputResult {
    /** The native library is not available for this device's ABI. */
    data object Unsupported : ThroughputResult
    data class Refused(val reason: RefusalReason) : ThroughputResult
    /** Another test is already running; the native session is single-use at a time. */
    data object Busy : ThroughputResult
    data class Finished(val outcome: ThroughputOutcome) : ThroughputResult
}

/** What a screen needs from the engine; lets a ViewModel be tested with a hand-written fake. */
interface ThroughputRunner {
    /** False on a device the native library is not built for; [measure] then returns [ThroughputResult.Unsupported]. */
    val isSupported: Boolean

    suspend fun measure(request: ThroughputRequest): ThroughputResult
}

/**
 * Runs one LAN throughput test at a time. Cancelling the calling coroutine cancels the native run,
 * which stops the actual traffic, and the call returns only after the native session has been
 * released, so a following test never overlaps a dying one.
 */
class ThroughputEngine internal constructor(
    private val networks: LanNetworkSource,
    private val native: IperfNative,
    private val ioDispatcher: CoroutineDispatcher,
) : ThroughputRunner {
    constructor(networks: LanNetworkSource) : this(networks, RealIperfNative, Dispatchers.IO)

    private val running = AtomicBoolean(false)

    override val isSupported: Boolean get() = native.isAvailable

    override suspend fun measure(request: ThroughputRequest): ThroughputResult {
        if (!native.isAvailable) return ThroughputResult.Unsupported
        val snapshot = networks.snapshot()
        when (val decision = LanTargetPolicy.decide(request, snapshot.state)) {
            is PolicyDecision.Refused -> return ThroughputResult.Refused(decision.reason)
            is PolicyDecision.Allowed -> Unit
        }
        if (!running.compareAndSet(false, true)) return ThroughputResult.Busy
        try {
            return ThroughputResult.Finished(runNative(request, snapshot))
        } finally {
            running.set(false)
        }
    }

    private suspend fun runNative(request: ThroughputRequest, snapshot: LanSnapshot): ThroughputOutcome =
        coroutineScope {
            val raw = async(ioDispatcher) {
                native.run(
                    host = request.host,
                    port = request.port,
                    seconds = request.seconds,
                    reverse = request.direction == ThroughputDirection.DOWNLOAD,
                    netHandle = snapshot.wifiNetworkHandle,
                    connectTimeoutMs = CONNECT_TIMEOUT_MS,
                )
            }
            val text = try {
                raw.await()
            } catch (cancel: CancellationException) {
                stopNative(raw)
                throw cancel
            }
            ThroughputResultParser.parse(text, request.direction)
        }

    /**
     * Cancels the native run and waits until it has returned. A cancel that arrives before the native
     * session has started would be reset by that start, so it is repeated until the run is over.
     */
    private suspend fun stopNative(raw: Deferred<String>) = withContext(NonCancellable) {
        while (!raw.isCompleted) {
            native.cancel()
            delay(CANCEL_RETRY_MS)
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 3_000
        const val CANCEL_RETRY_MS = 25L
    }
}
