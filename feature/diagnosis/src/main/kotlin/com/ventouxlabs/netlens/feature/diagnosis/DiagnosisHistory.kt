package com.ventouxlabs.netlens.feature.diagnosis

import android.content.Context
import com.ventouxlabs.netlens.core.data.dao.DnsHistoryDao
import com.ventouxlabs.netlens.core.data.dao.PingHistoryDao
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.dao.TracerouteHistoryDao
import com.ventouxlabs.netlens.core.data.model.DnsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.PingHistoryEntry
import com.ventouxlabs.netlens.core.data.model.TlsHistoryEntry
import com.ventouxlabs.netlens.core.data.model.TracerouteHistoryEntry
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** Read once per requested preview. Never collect tool history just for opening Diagnosis. */
internal class DiagnosisHistory @Inject constructor(
    private val ping: PingHistoryDao,
    private val dns: DnsHistoryDao,
    private val tls: TlsHistoryDao,
    private val trace: TracerouteHistoryDao,
) {
    suspend fun read(): SavedResults = withContext(Dispatchers.IO) {
        try {
            savedResults(
                ping.getRecent(1).first().firstOrNull(),
                dns.getRecent(1).first().firstOrNull(),
                tls.getRecent(1).first().firstOrNull(),
                trace.getRecent(1).first().firstOrNull(),
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            SavedResults(unavailable = true)
        }
    }
}

// Project history onto numbers and booleans. No host, answer text, certificate fields
// or hop addresses cross into the preview, including in error messages.
internal data class SavedResults(
    val ping: Ping? = null,
    val dns: Dns? = null,
    val tls: Tls? = null,
    val trace: Trace? = null,
    val unavailable: Boolean = false,
) {
    data class Ping(val time: Long, val sent: Int, val received: Int, val average: Float?)
    data class Dns(val time: Long, val answers: Int?)
    data class Tls(val time: Long, val checkPassed: Boolean)
    data class Trace(val time: Long, val hops: List<Int>?)
}

internal fun savedResults(
    ping: PingHistoryEntry?,
    dns: DnsHistoryEntry?,
    tls: TlsHistoryEntry?,
    trace: TracerouteHistoryEntry?,
) = SavedResults(
    ping = ping?.let {
        val average = it.avgMs.takeIf { ms -> it.receivedCount > 0 && ms.isFinite() && ms >= 0 }
        SavedResults.Ping(it.timestamp, it.sentCount, it.receivedCount, average)
    },
    dns = dns?.let {
        SavedResults.Dns(it.timestamp, decodeHistory<List<String>>(it.resultsJson)?.size)
    },
    tls = tls?.let { SavedResults.Tls(it.timestamp, it.isValid) },
    trace = trace?.let { entry ->
        val numbers = decodeHistory<List<Map<String, String>>>(entry.hopsJson)
            ?.takeIf { it.size == entry.hopCount && it.size in 1..255 }
            ?.mapNotNull { it["hop"]?.toIntOrNull()?.takeIf { number -> number in 1..255 } }
            ?.takeIf { it.size == entry.hopCount }
        SavedResults.Trace(entry.timestamp, numbers)
    },
)

private inline fun <reified T> decodeHistory(json: String): T? = try {
    if (json.length > 256_000) null else Json.decodeFromString<T>(json)
} catch (_: IllegalArgumentException) {
    null
}

internal fun diagnosisSummary(context: Context, verdict: Verdict, createdAt: Long, results: SavedResults): String {
    val formatter = DateFormat.getDateTimeInstance()
    fun time(millis: Long) = formatter.format(Date(millis))
    val unknown = context.getString(R.string.diagnosis_saved_unreadable)
    return buildString {
        appendLine(context.getString(R.string.diagnosis_report_title))
        appendLine(context.getString(R.string.diagnosis_summary_created, time(createdAt)))
        appendLine()
        appendLine(context.getString(verdict.primary.headline))
        for (finding in verdict.others) appendLine(context.getString(finding.headline))
        appendLine()
        appendLine(context.getString(R.string.diagnosis_saved_heading))
        if (results.unavailable) {
            appendLine(unknown)
        } else if (results == SavedResults()) {
            appendLine(context.getString(R.string.diagnosis_saved_empty))
        } else {
            appendLine(context.getString(R.string.diagnosis_saved_timing))
            results.ping?.let {
                appendLine(context.getString(R.string.diagnosis_saved_ping, time(it.time), it.received, it.sent))
                it.average?.let { ms -> appendLine(context.getString(R.string.diagnosis_saved_average, ms)) }
            }
            results.dns?.let {
                appendLine(context.getString(R.string.diagnosis_saved_dns, time(it.time), it.answers?.toString() ?: unknown))
            }
            results.tls?.let {
                val label = if (it.checkPassed) R.string.diagnosis_saved_tls_ok else R.string.diagnosis_saved_tls_failed
                appendLine(context.getString(label, time(it.time)))
            }
            results.trace?.let {
                appendLine(context.getString(R.string.diagnosis_saved_trace, time(it.time), it.hops?.joinToString() ?: unknown))
            }
        }
    }.trimEnd()
}
