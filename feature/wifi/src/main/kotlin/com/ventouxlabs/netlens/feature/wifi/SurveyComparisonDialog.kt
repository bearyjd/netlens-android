package com.ventouxlabs.netlens.feature.wifi

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionSummary
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyComparison
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SurveyComparisonDialog(
    sessions: List<WifiSurveySessionSummary>,
    compare: suspend (Long, Long) -> SurveyComparison?,
    onDismiss: () -> Unit,
) {
    var firstId by rememberSaveable { mutableStateOf<Long?>(null) }
    var secondId by rememberSaveable { mutableStateOf<Long?>(null) }
    val first = sessions.find { it.id == firstId }
    val second = sessions.find { it.id == secondId }
    var result by remember(firstId, secondId) { mutableStateOf<SurveyComparison?>(null) }
    var loading by remember(firstId, secondId) { mutableStateOf(secondId != null) }
    LaunchedEffect(first?.id, second?.id) {
        if (first != null && second != null) {
            result = compare(first.id, second.id)
            loading = false
        }
    }
    val ready = result?.takeIf { first != null && second != null && !loading }
    var exporting by remember(firstId, secondId) { mutableStateOf(false) }
    if (exporting && ready != null) {
        val resources = LocalContext.current.resources
        WifiReportDialog(
            title = stringResource(R.string.wifi_survey_compare_title),
            csv = remember(ready) { comparisonCsv(ready) },
            text = remember(ready) { comparisonText(resources, ready) },
            onClose = { exporting = false },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_survey_compare_title)) },
        text = {
            when {
                sessions.size < 2 || firstId != null && first == null || secondId != null && second == null ->
                    Text(stringResource(R.string.wifi_survey_compare_unavailable))
                secondId == null -> LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Text(
                            if (first == null) stringResource(R.string.wifi_survey_compare_pick_first)
                            else stringResource(R.string.wifi_survey_compare_pick_second, surveyLabel(first.name, first.startedAt)),
                        )
                    }
                    items(sessions.filter { it.id != firstId }, key = { it.id }) { session ->
                        ListItem(
                            modifier = Modifier.clickable(role = Role.Button) {
                                if (firstId == null) firstId = session.id else secondId = session.id
                            },
                            headlineContent = { Text(surveyLabel(session.name, session.startedAt)) },
                        )
                    }
                }
                loading -> LinearProgressIndicator()
                else -> {
                    if (ready == null) Text(stringResource(R.string.wifi_survey_compare_unavailable))
                    else SurveyComparisonContent(ready)
                }
            }
        },
        dismissButton = {
            if (ready != null) {
                TextButton(onClick = { exporting = true }) { Text(stringResource(R.string.wifi_export_preview)) }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.wifi_survey_compare_close)) }
        },
    )
}

@Composable
internal fun SurveyComparisonContent(result: SurveyComparison) {
    LazyColumn(
        modifier = Modifier.heightIn(max = 400.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(stringResource(R.string.wifi_survey_compare_earlier, surveyLabel(result.earlier.name, result.earlier.startedAt)))
            Text(stringResource(R.string.wifi_survey_compare_later, surveyLabel(result.later.name, result.later.startedAt)))
        }
        item { Text(stringResource(R.string.wifi_survey_compare_limits), style = MaterialTheme.typography.bodySmall) }
        if (result.spots.isEmpty()) item { Text(stringResource(R.string.wifi_survey_compare_no_matches)) }
        if (result.ambiguousNames > 0) {
            item {
                Text(pluralStringResource(R.plurals.wifi_survey_compare_duplicates, result.ambiguousNames, result.ambiguousNames))
            }
        }
        if (result.unmatchedNames > 0) {
            item {
                Text(pluralStringResource(R.plurals.wifi_survey_compare_unmatched, result.unmatchedNames, result.unmatchedNames))
            }
        }
        items(result.spots) { spot ->
            Text(spot.label, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.wifi_survey_compare_signal, spot.earlierRssi, spot.laterRssi, spot.changeDb))
            Text(
                stringResource(spot.servingAp.labelResource()),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun surveyLabel(name: String, startedAt: Long): String {
    val safeName = DisplayText.flatten(name) ?: stringResource(R.string.wifi_survey_compare_unnamed)
    val time = remember(startedAt) { DateFormat.getDateTimeInstance().format(Date(startedAt)) }
    return stringResource(R.string.wifi_survey_compare_session, "\u2068$safeName\u2069", time)
}
