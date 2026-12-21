package com.ventouxlabs.netlens.feature.diagnosis

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import kotlinx.coroutines.launch

@Composable
fun DiagnosisScreen(
    onBack: () -> Unit,
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    viewModel: DiagnosisViewModel = hiltViewModel(),
    onAddTile: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val endpoint by viewModel.endpointResult.collectAsStateWithLifecycle()
    val probing by viewModel.isProbing.collectAsStateWithLifecycle()
    val isPro by LocalProStatus.current.isPro.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val title = stringResource(R.string.diagnosis_report_title)
    // The passive check reads Android's own state and sends nothing, so it runs on open. The endpoint
    // check sends traffic and stays behind its own button.
    LaunchedEffect(Unit) {
        if (viewModel.uiState.value == DiagnosisState.Ready) viewModel.check()
    }
    DiagnosisContent(
        onAddTile = onAddTile,
        state = state,
        endpoint = endpoint,
        probing = probing,
        onBack = onBack,
        onCheck = viewModel::check,
        readSaved = viewModel.readSaved,
        onCheckEndpoint = viewModel::checkEndpoint,
        onNavigateToTool = onNavigateToTool,
        onCopyReport = { report -> ResultExporter.copyToClipboard(context, title, report) },
        onShareReport = if (isPro) {
            { report -> ResultExporter.shareAsText(context, title, report) }
        } else null,
        onShareCsv = if (isPro) {
            { csv -> shareDiagnosisCsv(context, title, csv) }
        } else null,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiagnosisContent(
    state: DiagnosisState,
    endpoint: DefaultNetworkProbeResult?,
    probing: Boolean,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onCheckEndpoint: () -> Unit,
    onCopyReport: (String) -> Unit,
    onShareReport: ((String) -> Unit)?,
    onShareCsv: ((String) -> Unit)?,
    onAddTile: (() -> Unit)? = null,
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    readSaved: suspend () -> SavedResults = { SavedResults() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadingSummary by remember { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    var previewIsCsv by rememberSaveable { mutableStateOf(false) }
    val evidence = (state as? DiagnosisState.Finished)?.evidence
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val verdict = if (state == DiagnosisState.Checking || probing) null else diagnose(evidence, endpoint)
    preview?.let { report ->
        val onShare = if (previewIsCsv) onShareCsv else onShareReport
        DiagnosisReportDialog(
            report = report,
            isCsv = previewIsCsv,
            onDismiss = { preview = null },
            onCopy = { onCopyReport(report) },
            onShare = onShare?.let { share -> { share(report) } },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.diagnosis_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.diagnosis_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.diagnosis_intro))
            Button(onClick = onCheck, enabled = !loadingSummary && state != DiagnosisState.Checking) {
                Text(stringResource(R.string.diagnosis_check))
            }
            if (state == DiagnosisState.Checking) LinearProgressIndicator(Modifier.fillMaxWidth())
            verdict?.let { VerdictCard(it) { step -> onNavigateToTool(step.route, step.query) } }
            if (state is DiagnosisState.Finished && onAddTile != null) {
                TextButton(onClick = onAddTile) { Text(stringResource(R.string.diagnosis_add_tile)) }
            }
            Text(stringResource(R.string.diagnosis_endpoint_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.diagnosis_endpoint_intro, DefaultNetworkProbe.HOST, DefaultNetworkProbe.PORT))
            Button(onClick = onCheckEndpoint, enabled = !loadingSummary && !probing) {
                Text(stringResource(R.string.diagnosis_endpoint_action))
            }
            if (probing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (evidence != null || endpoint != null) {
                TextButton(onClick = { showDetails = !showDetails }) {
                    Text(stringResource(if (showDetails) R.string.diagnosis_details_hide else R.string.diagnosis_details_show))
                }
            }
            if (showDetails) {
                evidence?.let { EvidenceCard(networkSection(it, context::getString)) }
                endpoint?.let { EvidenceCard(endpointSection(it, context::getString)) }
            }
            if (evidence != null || endpoint != null) {
                val canPreview = !loadingSummary && !probing && state != DiagnosisState.Checking
                if (verdict != null) {
                    OutlinedButton(
                        onClick = {
                            if (!loadingSummary) {
                                loadingSummary = true
                                val requestedAt = System.currentTimeMillis()
                                scope.launch {
                                    try {
                                        val results = readSaved()
                                        previewIsCsv = false
                                        preview = diagnosisSummary(context, verdict, requestedAt, results)
                                    } finally {
                                        loadingSummary = false
                                    }
                                }
                            }
                        },
                        enabled = canPreview,
                    ) {
                        Text(stringResource(R.string.diagnosis_summary_preview))
                    }
                    if (loadingSummary) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                OutlinedButton(
                    onClick = {
                        previewIsCsv = false
                        preview = diagnosisReport(evidence, endpoint, context::getString)
                    },
                    enabled = canPreview,
                ) {
                    Text(stringResource(R.string.diagnosis_report_preview))
                }
                OutlinedButton(
                    onClick = {
                        previewIsCsv = true
                        preview = diagnosisCsv(evidence, endpoint, context::getString)
                    },
                    enabled = canPreview,
                ) {
                    Text(stringResource(R.string.diagnosis_csv_preview))
                }
            }
        }
    }
}

@Composable
private fun DiagnosisReportDialog(
    report: String,
    isCsv: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onShare: (() -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isCsv) R.string.diagnosis_csv_preview else R.string.diagnosis_report_preview)) },
        text = {
            Column(
                Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.diagnosis_report_privacy))
                // labelSmall is the monospace role, which keeps CSV columns and quotes legible.
                Text(report, style = if (isCsv) MaterialTheme.typography.labelSmall else LocalTextStyle.current)
            }
        },
        confirmButton = {
            TextButton(onClick = onCopy) { Text(stringResource(R.string.diagnosis_report_copy)) }
            if (onShare != null) {
                TextButton(onClick = onShare) { Text(stringResource(R.string.diagnosis_report_share)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.diagnosis_report_close)) } },
    )
}

@Composable
private fun EvidenceCard(section: DiagnosisSection) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(section.title, style = MaterialTheme.typography.titleMedium)
            section.lines.forEach { line ->
                Column {
                    line.label?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
                    Text(line.value, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerdictCard(verdict: Verdict, onStep: (NextStep) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (verdict.primary.severity) {
        Severity.PROBLEM -> colors.errorContainer to colors.onErrorContainer
        Severity.OK -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    ElevatedCard(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.elevatedCardColors(containerColor = container, contentColor = content),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(verdict.primary.headline), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(verdict.primary.detail), style = MaterialTheme.typography.bodyMedium)
            StepChips(verdict.primary.steps, onStep)
            if (verdict.others.isNotEmpty()) {
                Text(stringResource(R.string.diagnosis_verdict_other), style = MaterialTheme.typography.labelLarge)
                verdict.others.forEach { other ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(other.headline), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(other.detail), style = MaterialTheme.typography.bodySmall)
                        StepChips(other.steps, onStep)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepChips(steps: List<NextStep>, onStep: (NextStep) -> Unit) {
    if (steps.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEach { step ->
            AssistChip(onClick = { onStep(step) }, label = { Text(stringResource(step.label)) })
        }
    }
}
