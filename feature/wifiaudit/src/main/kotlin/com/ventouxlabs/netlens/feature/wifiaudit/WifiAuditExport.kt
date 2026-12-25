package com.ventouxlabs.netlens.feature.wifiaudit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.wifiaudit.model.AuditSeverity
import com.ventouxlabs.netlens.feature.wifiaudit.model.WifiAuditUiState

/** The findings on screen. Dismissed ones are only counted, so that a shorter list does not read as a clean one. */
internal fun wifiAuditExportText(state: WifiAuditUiState, text: (UiText.Resource) -> String): String = buildString {
    fun line(value: UiText) = when (value) {
        is UiText.Dynamic -> value.value
        is UiText.Resource -> text(value)
    }
    appendLine(text(UiText.Resource(R.string.wifiaudit_title)))
    val network = state.ssid.orEmpty().ifBlank { text(UiText.Resource(R.string.wifiaudit_export_unnamed)) }
    appendLine(text(UiText.Resource(R.string.wifiaudit_export_network, listOf(network))))
    val (dismissed, shown) = state.findings.partition { it.id in state.dismissedIds }
    shown.forEach { finding ->
        appendLine()
        appendLine("[${text(UiText.Resource(finding.severity.label))}] ${line(finding.title)}")
        appendLine("  ${line(finding.description)}")
        appendLine("  ${line(finding.guidance)}")
    }
    if (dismissed.isNotEmpty()) {
        appendLine()
        appendLine(text(UiText.Resource(R.string.wifiaudit_export_dismissed, listOf(dismissed.size.toString()))))
    }
}.trimEnd()

private val AuditSeverity.label: Int
    get() = when (this) {
        AuditSeverity.Critical -> R.string.wifiaudit_severity_critical
        AuditSeverity.Warning -> R.string.wifiaudit_severity_warning
        AuditSeverity.Info -> R.string.wifiaudit_severity_info
        AuditSeverity.Pass -> R.string.wifiaudit_severity_pass
    }

/** Copy and share for the toolbar. Share is Pro-only, as in the other tools. */
@Composable
internal fun WifiAuditExportActions(state: WifiAuditUiState) {
    val context = LocalContext.current
    val isPro by LocalProStatus.current.isPro.collectAsStateWithLifecycle()
    val title = stringResource(R.string.wifiaudit_title)
    val build = { wifiAuditExportText(state) { context.getString(it.resId, *it.args.toTypedArray()) } }
    ResultActions(
        hasResults = !state.isAuditing && state.findings.isNotEmpty(),
        isPro = isPro,
        onCopy = { ResultExporter.copyToClipboard(context, title, build()) },
        copyContentDescription = stringResource(R.string.wifiaudit_cd_copy),
        onShare = { ResultExporter.shareAsText(context, title, build()) },
        shareContentDescription = stringResource(R.string.wifiaudit_cd_share),
    )
}
