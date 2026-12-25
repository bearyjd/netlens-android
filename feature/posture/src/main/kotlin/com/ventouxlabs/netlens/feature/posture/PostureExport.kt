package com.ventouxlabs.netlens.feature.posture

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.posture.model.PostureScore

internal fun postureExportText(score: PostureScore, text: (UiText.Resource) -> String): String = buildString {
    appendLine(text(UiText.Resource(R.string.posture_title)))
    val points = text(UiText.Resource(R.string.posture_score_format, listOf(score.numericScore)))
    appendLine(text(UiText.Resource(R.string.posture_export_grade, listOf(score.grade, points))))
    appendLine(text(UiText.Resource(gradeDescription(score.grade))))
    score.factors.forEach { factor ->
        appendLine()
        appendLine("${factor.factor.displayName}: ${factor.label}")
        appendLine("  ${factor.detail}")
    }
}.trimEnd()

/** Copy and share for the toolbar. Share is Pro-only, as in the other tools. */
@Composable
internal fun PostureExportActions(score: PostureScore?) {
    val context = LocalContext.current
    val isPro by LocalProStatus.current.isPro.collectAsStateWithLifecycle()
    val title = stringResource(R.string.posture_title)
    val build = { score?.let { s -> postureExportText(s) { context.getString(it.resId, *it.args.toTypedArray()) } }.orEmpty() }
    ResultActions(
        hasResults = score != null,
        isPro = isPro,
        onCopy = { ResultExporter.copyToClipboard(context, title, build()) },
        copyContentDescription = stringResource(R.string.posture_cd_copy),
        onShare = { ResultExporter.shareAsText(context, title, build()) },
        shareContentDescription = stringResource(R.string.posture_cd_share),
    )
}
