package com.ventouxlabs.netlens.core.iperf

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Turns the native bridge's `rc|cancelled|errno|errstr|hookCalls|bindFailures|swept` header plus
 * iperf's JSON into a typed outcome. Nothing from the JSON reaches the UI except these numbers; the
 * server's text is never returned.
 */
internal object ThroughputResultParser {
    private const val MAX_RESULT_CHARS = 1_000_000

    fun parse(raw: String, direction: ThroughputDirection): ThroughputOutcome {
        if (raw.length > MAX_RESULT_CHARS) return ThroughputOutcome.Failed(0, "result too large")
        val newline = raw.indexOf('\n')
        val header = (if (newline >= 0) raw.substring(0, newline) else raw).split('|', limit = 7)
        if (header.size < 7) return ThroughputOutcome.Failed(0, "malformed result")
        val rc = header[0].toIntOrNull() ?: return ThroughputOutcome.Failed(0, "malformed result")
        if (header[1] == "1") return ThroughputOutcome.Cancelled
        val errno = header[2].toIntOrNull() ?: 0
        if (rc != 0) return ThroughputOutcome.Failed(errno, header[3])

        val json = if (newline >= 0) raw.substring(newline + 1) else ""
        return runCatching {
            val end = Json.parseToJsonElement(json).jsonObject["end"]?.jsonObject
            val sum = end?.sumFor(direction) ?: return ThroughputOutcome.Failed(errno, "no summary in result")
            val bytes = sum["bytes"]?.jsonPrimitive?.longOrNull
            val bps = sum["bits_per_second"]?.jsonPrimitive?.doubleOrNull
            val seconds = sum["seconds"]?.jsonPrimitive?.doubleOrNull
            if (bytes == null || bps == null || seconds == null || bytes < 0 || bps < 0 || !bps.isFinite()) {
                ThroughputOutcome.Failed(errno, "invalid summary in result")
            } else {
                ThroughputOutcome.Completed(bytes, bps, seconds)
            }
        }.getOrElse { ThroughputOutcome.Failed(errno, "unreadable result") }
    }

    private fun JsonObject.sumFor(direction: ThroughputDirection): JsonObject? {
        val key = if (direction == ThroughputDirection.UPLOAD) "sum_sent" else "sum_received"
        return this[key]?.jsonObject
    }
}
