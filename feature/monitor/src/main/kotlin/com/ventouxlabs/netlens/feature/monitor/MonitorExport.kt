package com.ventouxlabs.netlens.feature.monitor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.data.model.EndpointCheck
import com.ventouxlabs.netlens.core.data.model.MonitoredEndpoint
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.monitor.model.EndpointStatus
import com.ventouxlabs.netlens.feature.monitor.model.MonitorUiState
import com.ventouxlabs.netlens.feature.monitor.model.endpointStatus
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What is on screen: the open endpoint with its checks, or every endpoint with its latest check. */
internal fun monitorExportText(state: MonitorUiState, text: (UiText.Resource) -> String): String = buildString {
    val selected = state.selectedEndpoint
    if (selected != null) {
        appendLine(heading(selected))
        appendLine(text(UiText.Resource(R.string.monitor_export_threshold, listOf(selected.latencyThresholdMs.toString()))))
        appendLine(text(UiText.Resource(R.string.monitor_export_checks, listOf(state.checks.size.toString()))))
        state.checks.forEach { appendLine("  ${summary(it, selected, text)}") }
    } else {
        appendLine(text(UiText.Resource(R.string.monitor_title)))
        state.endpoints.forEach { endpoint ->
            appendLine()
            appendLine(heading(endpoint))
            appendLine("  ${summary(state.latestChecksByEndpointId[endpoint.id], endpoint, text)}")
        }
    }
}.trimEnd()

private fun heading(endpoint: MonitoredEndpoint): String =
    listOf(DisplayText.flatten(endpoint.label).orEmpty(), shareableUrl(endpoint.url))
        .filter(String::isNotBlank)
        .joinToString(" — ")

/**
 * [url] without what may be secret: a user name and password, the query and the fragment. Health
 * check addresses often hold a token there. "?…" shows that something was left out.
 */
internal fun shareableUrl(url: String): String {
    val parsed = runCatching { URL(url) }.getOrNull() ?: return ""
    if (parsed.host.isNullOrBlank()) return ""
    val port = if (parsed.port == -1) "" else ":${parsed.port}"
    val rest = if (parsed.query != null || parsed.ref != null) "?…" else ""
    return DisplayText.flatten("${parsed.protocol}://${parsed.host}$port${parsed.path}$rest").orEmpty()
}

// The saved error text is left out: a timeout message quotes the whole address, query included.
private fun summary(check: EndpointCheck?, endpoint: MonitoredEndpoint, text: (UiText.Resource) -> String): String {
    val status = text(
        UiText.Resource(
            when (endpointStatus(check, endpoint.latencyThresholdMs)) {
                EndpointStatus.Up -> R.string.monitor_status_up
                EndpointStatus.Slow -> R.string.monitor_status_slow
                EndpointStatus.Down -> R.string.monitor_status_down
                EndpointStatus.NoData -> R.string.monitor_status_no_data
            },
        ),
    )
    if (check == null) return status
    val answer = if (check.statusCode > 0) {
        "HTTP ${check.statusCode}"
    } else {
        text(UiText.Resource(R.string.monitor_export_no_response))
    }
    val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(check.timestamp))
    return "$time · $status · $answer · ${check.latencyMs} ms"
}

/** Copy and share for the toolbar. Share is Pro-only, as in the other tools. */
@Composable
internal fun MonitorExportActions(state: MonitorUiState) {
    val context = LocalContext.current
    val isPro by LocalProStatus.current.isPro.collectAsStateWithLifecycle()
    val title = stringResource(R.string.monitor_title)
    val build = { monitorExportText(state) { context.getString(it.resId, *it.args.toTypedArray()) } }
    val hasResults = if (state.selectedEndpoint != null) {
        state.checks.isNotEmpty()
    } else {
        state.endpoints.any { it.id in state.latestChecksByEndpointId }
    }
    ResultActions(
        hasResults = hasResults,
        isPro = isPro,
        onCopy = { ResultExporter.copyToClipboard(context, title, build()) },
        copyContentDescription = stringResource(R.string.monitor_cd_copy),
        onShare = { ResultExporter.shareAsText(context, title, build()) },
        shareContentDescription = stringResource(R.string.monitor_cd_share),
    )
}
