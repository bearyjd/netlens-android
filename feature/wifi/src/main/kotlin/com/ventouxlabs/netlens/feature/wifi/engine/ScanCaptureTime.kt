package com.ventouxlabs.netlens.feature.wifi.engine

/**
 * Converts `ScanResult.timestamp` values (microseconds since boot) into the wall-clock time of the
 * newest one. Returns null rather than guessing when Android gives no usable timestamp.
 */
internal fun captureTimeMs(
    resultTimestampsUs: List<Long>,
    elapsedRealtimeMs: Long,
    nowMs: Long,
): Long? {
    val newestUs = resultTimestampsUs.filter { it > 0L }.maxOrNull() ?: return null
    val ageMs = elapsedRealtimeMs - newestUs / 1000
    return if (ageMs < 0L) null else nowMs - ageMs
}
