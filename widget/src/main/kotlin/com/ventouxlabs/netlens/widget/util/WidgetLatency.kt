package com.ventouxlabs.netlens.widget.util

import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import kotlinx.coroutines.CancellationException

/** The host both of the widget's latency readings probe. */
internal const val WIDGET_PROBE_HOST = "8.8.8.8"

/** The widget's two latency readings, each -1 when unavailable. */
internal data class WidgetLatency(val tcpMs: Long, val pingMs: Int) {
    companion object {
        val UNAVAILABLE = WidgetLatency(tcpMs = -1L, pingMs = -1)
    }
}

/**
 * Takes both readings, or neither under a VPN that answers probes itself: it would time its own
 * reply. Both probe [WIDGET_PROBE_HOST] unbound, so [detector] is asked once per refresh, and not
 * at all while offline.
 */
internal suspend fun measureWidgetLatency(
    isConnected: Boolean,
    detector: ProbeInterceptionDetector,
    tcpConnectMs: suspend (host: String) -> Long,
    pingMs: suspend (host: String) -> Int?,
): WidgetLatency {
    if (!isConnected || detector.isIntercepted(WIDGET_PROBE_HOST)) return WidgetLatency.UNAVAILABLE
    val tcp = try {
        tcpConnectMs(WIDGET_PROBE_HOST)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        WidgetLatency.UNAVAILABLE.tcpMs
    }
    return WidgetLatency(tcpMs = tcp, pingMs = pingMs(WIDGET_PROBE_HOST) ?: WidgetLatency.UNAVAILABLE.pingMs)
}
