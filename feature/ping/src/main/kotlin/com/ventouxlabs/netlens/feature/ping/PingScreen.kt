package com.ventouxlabs.netlens.feature.ping

import com.ventouxlabs.netlens.core.ui.IpVersionChips
import com.ventouxlabs.netlens.core.network.parseIpLiteral
import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.feature.ping.engine.isValidPingHost
import com.ventouxlabs.netlens.core.network.HostName
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.HostSuggestionChips
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.orderHostSuggestions
import com.ventouxlabs.netlens.core.ui.resolve
import com.ventouxlabs.netlens.core.ui.StatItem
import com.ventouxlabs.netlens.core.ui.swipeToFillSuggestion
import com.ventouxlabs.netlens.core.ui.withTabularFigures
import com.ventouxlabs.netlens.feature.ping.model.PingMode
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import com.ventouxlabs.netlens.feature.ping.model.PingSummary
import com.ventouxlabs.netlens.feature.ping.model.PingTimelineEntry
import com.ventouxlabs.netlens.feature.ping.model.PingUiState
import com.ventouxlabs.netlens.feature.ping.model.Recovery
import com.ventouxlabs.netlens.feature.ping.model.TimeoutEvidence
import com.ventouxlabs.netlens.feature.ping.model.pingTimeline

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PingScreen(
    takeRun: (String) -> String? = { null },
    onBack: () -> Unit = {},
    initialHost: String? = null,
    modifier: Modifier = Modifier,
    viewModel: PingViewModel = hiltViewModel(),
    savedTargetsViewModel: SavedPingTargetsViewModel = hiltViewModel(),
    suggestionsViewModel: PingSuggestionsViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialHost) {
        if (initialHost != null) {
            viewModel.applyInitialHost(initialHost)
            if (takeRun(initialHost) != null) viewModel.runFixed(initialHost, 4)
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val savedTargetsState by savedTargetsViewModel.state.collectAsStateWithLifecycle()
    val suggestionSources by suggestionsViewModel.sources.collectAsStateWithLifecycle()
    // Coming back to the screen and the end of a run are the moments the network is likely to have
    // changed, and a gateway chip from the previous network would point at the wrong router.
    LifecycleResumeEffect(state.isPinging) {
        suggestionsViewModel.refreshGateway()
        onPauseOrDispose {}
    }
    var showSavedTargets by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showSavedTargets) {
        if (showSavedTargets) savedTargetsViewModel.refresh()
    }
    if (showSavedTargets) {
        SavedPingTargetsDialog(
            state = savedTargetsState,
            canOpen = !state.isPinging,
            onRun = { id ->
                val target = savedTargetsViewModel.targetToOpen(id)
                val count = target?.packetCount
                if (count != null && viewModel.runFixed(target.host, count)) showSavedTargets = false
            },
            onOpen = { id ->
                val target = savedTargetsViewModel.targetToOpen(id)
                if (target != null && viewModel.loadTarget(target)) showSavedTargets = false
            },
            onRemove = savedTargetsViewModel::remove,
            onRetry = savedTargetsViewModel::refresh,
            onDismiss = { showSavedTargets = false },
        )
    }
    if (savedTargetsState.draft != null) {
        SavePingTargetDialog(
            state = savedTargetsState,
            onSave = savedTargetsViewModel::save,
            onDismiss = savedTargetsViewModel::dismissSave,
        )
    }
    val context = LocalContext.current
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()
    val exportVpnWarning = stringResource(R.string.ping_export_warning_vpn_answered)
    val pausedTooLongNote = stringResource(R.string.ping_ended_paused_too_long)

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ping_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                actions = {
                    val resultTarget = state.resultTarget
                    if (!state.isPinging && state.results.isNotEmpty() && resultTarget != null) {
                        IconButton(onClick = { savedTargetsViewModel.beginSave(resultTarget) }) {
                            Icon(Icons.Default.BookmarkAdd, stringResource(R.string.ping_save_target))
                        }
                    }
                    IconButton(onClick = { showSavedTargets = true }) {
                        Icon(Icons.Default.Bookmark, stringResource(R.string.ping_saved_targets))
                    }
                    ResultActions(
                        hasResults = state.results.isNotEmpty(),
                        isPro = isPro,
                        onCopy = {
                            ResultExporter.copyToClipboard(context, "Ping", viewModel.buildExportText(exportVpnWarning, pausedTooLongNote))
                        },
                        copyContentDescription = stringResource(R.string.ping_cd_copy_results),
                        onShare = {
                            val text = viewModel.buildExportText(exportVpnWarning, pausedTooLongNote)
                            ResultExporter.shareAsText(context, "Ping Results", text)
                        },
                        shareContentDescription = stringResource(R.string.ping_cd_share),
                    )
                },
            )
        },
    ) { innerPadding ->
        PingContent(
            state = state,
            onHostChange = viewModel::onHostChange,
            onModeChanged = viewModel::onModeChanged,
            onCountChanged = viewModel::onCountChanged,
            onIpVersionChanged = viewModel::onIpVersionChanged,
            onStartPing = viewModel::startPing,
            onStopPing = viewModel::stopPing,
            onPausePing = viewModel::pausePing,
            onResumePing = viewModel::resumePing,
            onRecheckLocalNetwork = viewModel::refreshLocalNetworkAccess,
            suggestions = suggestionSources,
            onCopyResults = {
                ResultExporter.copyToClipboard(context, "Ping", viewModel.buildExportText(exportVpnWarning, pausedTooLongNote))
            },
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
// `internal`, not `private`: the composition smoke tests render this directly.
// Still module-scoped — nothing is exposed outside :feature:ping.
internal fun PingContent(
    state: PingUiState,
    onHostChange: (String) -> Unit,
    onModeChanged: (PingMode) -> Unit,
    onCountChanged: (Int) -> Unit,
    onStartPing: (String, Int) -> Unit,
    onStopPing: () -> Unit,
    onPausePing: () -> Unit,
    onResumePing: () -> Unit,
    onCopyResults: () -> Unit,
    onRecheckLocalNetwork: () -> Unit,
    modifier: Modifier = Modifier,
    onIpVersionChanged: (IpVersion) -> Unit = {},
    suggestions: HostSuggestionSources = HostSuggestionSources(),
) {
    val context = LocalContext.current
    val countOptions = listOf(4, 8, 16)
    val listState = rememberLazyListState()

    // Saveable: a rotation while the permission dialog is open recreates the screen before the answer.
    var pendingHost by rememberSaveable { mutableStateOf("") }
    var pendingCount by rememberSaveable { mutableIntStateOf(0) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ ->
        onStartPing(pendingHost, pendingCount)
    }

    val timeline = remember(state.results, state.pauses) { pingTimeline(state.results, state.pauses) }

    LaunchedEffect(timeline.size) {
        if (timeline.isNotEmpty()) {
            listState.animateScrollToItem(timeline.lastIndex)
        }
    }

    val blockedScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(state.localNetworkBlocked) { blockedScroll.scrollTo(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            // The notice can fill a small screen, so the form below it must stay within reach.
            // A blocked run has no results, so no list is nested in the scroll.
            .then(if (state.localNetworkBlocked) Modifier.verticalScroll(blockedScroll) else Modifier)
            .padding(16.dp),
    ) {
        // First, so that it is in view when a run is refused.
        if (state.localNetworkBlocked) {
            LocalNetworkBlockedNotice(onRecheck = onRecheckLocalNetwork)
            Spacer(modifier = Modifier.height(12.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = state.host,
                onValueChange = onHostChange,
                label = { Text(stringResource(R.string.ping_label_host)) },
                placeholder = { Text(stringResource(R.string.ping_placeholder_host)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .weight(1f)
                    .swipeToFillSuggestion(
                        suggestion = stringResource(R.string.ping_suggestion_host),
                        enabled = state.host.isEmpty(),
                        actionLabel = stringResource(
                            R.string.ping_action_use_example,
                            stringResource(R.string.ping_suggestion_host),
                        ),
                        onFill = onHostChange,
                    ),
            )
            if (state.results.isNotEmpty()) {
                IconButton(onClick = onCopyResults) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.ping_cd_copy_results),
                    )
                }
            }
        }

        // Fills the field and nothing more: a tap never starts a run.
        val chips = remember(suggestions, state.host) { orderHostSuggestions(suggestions, state.host) }
        Spacer(modifier = Modifier.height(8.dp))
        // Disabled, not removed, during a run: removing the row would move the controls under it.
        HostSuggestionChips(
            suggestions = chips,
            onPaste = { raw ->
                val host = HostName.fromClipboard(raw)?.takeIf(::isValidPingHost)
                if (host != null) onHostChange(host)
                host != null
            },
            onPick = { onHostChange(it.host) },
            enabled = !state.isPinging,
        )

        Spacer(modifier = Modifier.height(12.dp))

        ModeSelector(
            selectedMode = state.mode,
            onModeChanged = onModeChanged,
            enabled = !state.isPinging,
        )

        Spacer(modifier = Modifier.height(12.dp))

        if (state.mode == PingMode.FIXED) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                countOptions.forEach { count ->
                    FilterChip(
                        selected = state.selectedCount == count,
                        onClick = { onCountChanged(count) },
                        label = { Text("$count") },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // An address already says which version it is.
        IpVersionChips(
            selected = state.ipVersion,
            onSelect = onIpVersionChanged,
            enabled = !state.isPinging && parseIpLiteral(state.host.trim()) == null,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.isPinging && state.mode == PingMode.CONTINUOUS) {
                // Takes the Start button's place, which can do nothing while a run is going.
                OutlinedButton(
                    onClick = if (state.isPaused) onResumePing else onPausePing,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(if (state.isPaused) R.string.ping_button_resume else R.string.ping_button_pause))
                }
            } else {
                Button(
                    onClick = {
                        // Another refused run shows the same notice, which may be scrolled out of view.
                        scope.launch { blockedScroll.scrollTo(0) }
                        if (state.mode == PingMode.CONTINUOUS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED
                        ) {
                            pendingHost = state.host
                            pendingCount = state.selectedCount
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onStartPing(state.host, state.selectedCount)
                        }
                    },
                    enabled = state.host.isNotBlank() && !state.isPinging,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.ping_button_start))
                }
            }

            if (state.isPinging && state.mode == PingMode.CONTINUOUS) {
                Button(
                    onClick = onStopPing,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.ping_button_stop))
                }
            } else if (state.isPinging) {
                OutlinedButton(
                    onClick = onStopPing,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.ping_button_stop))
                }
            }
        }

        state.error?.let { error ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = error.resolve(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (state.endedPausedTooLong) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.ping_ended_paused_too_long),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        vpnWarning(state)?.let { warning ->
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        if (state.isPinging && state.mode == PingMode.CONTINUOUS && state.totalSent > 0) {
            Spacer(modifier = Modifier.height(12.dp))
            LiveStatsBar(state = state)
        }

        if (state.results.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            // A pause is an empty slot, so what was measured before and after it is not adjacent.
            val slots = timeline.map { (it as? PingTimelineEntry.Sample)?.result }
            val chartSlots = if (state.mode == PingMode.CONTINUOUS) slots.takeLast(60) else slots
            val chart = chartSummary(chartSlots)
            val chartDescription = stringResource(
                R.string.ping_cd_chart,
                pluralStringResource(R.plurals.ping_cd_chart_replies, chart.replies, chart.replies),
                pluralStringResource(R.plurals.ping_cd_chart_timeouts, chart.timeouts, chart.timeouts),
                pluralStringResource(R.plurals.ping_cd_chart_pauses, chart.pauses, chart.pauses),
            )
            LatencyBarChart(
                slots = chartSlots,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .semantics { contentDescription = chartDescription },
            )
        }

        if (!state.isPinging || state.mode == PingMode.FIXED) {
            state.summary?.let { summary ->
                Spacer(modifier = Modifier.height(12.dp))
                SummaryCard(summary = summary)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!state.localNetworkBlocked) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(
                    timeline,
                    key = { entry ->
                        when (entry) {
                            is PingTimelineEntry.Sample -> "sample:${entry.result.segment}:${entry.result.sequenceNumber}"
                            is PingTimelineEntry.Unsampled -> "pause:${entry.pause.segment}"
                        }
                    },
                ) { entry ->
                    when (entry) {
                        is PingTimelineEntry.Sample -> ResultRow(result = entry.result, recovery = entry.recovery)
                        is PingTimelineEntry.Unsampled -> PauseRow(durationMs = entry.pause.durationMs)
                    }
                }
            }
        }
    }
}

@StringRes
internal fun timeoutLabel(evidence: TimeoutEvidence): Int = when (evidence) {
    TimeoutEvidence.REPORTED -> R.string.ping_result_timeout
    TimeoutEvidence.SEQUENCE_GAP -> R.string.ping_result_inferred_timeout
    TimeoutEvidence.SILENCE -> R.string.ping_result_unconfirmed
}

@StringRes
internal fun recoveryLabel(recovery: Recovery): Int = when (recovery) {
    Recovery.AFTER_NO_REPLY -> R.string.ping_result_first_after_gap
    Recovery.AFTER_PAUSE -> R.string.ping_result_first_after_pause
}

/** The warning to show about a VPN answering probes, if any. */
@StringRes
internal fun vpnWarning(state: PingUiState): Int? = when {
    state.vpnAnswering -> R.string.ping_warning_vpn_answering
    state.vpnAnsweredDuringRun -> R.string.ping_warning_vpn_answered_earlier
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(
    selectedMode: PingMode,
    onModeChanged: (PingMode) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        PingMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = selectedMode == mode,
                onClick = { onModeChanged(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, PingMode.entries.size),
                enabled = enabled,
            ) {
                Text(
                    if (mode == PingMode.FIXED) {
                        stringResource(R.string.ping_mode_fixed)
                    } else {
                        stringResource(R.string.ping_mode_continuous)
                    },
                )
            }
        }
    }
}

@Composable
private fun LiveStatsBar(state: PingUiState, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.ping_continuous_elapsed, formatElapsed(state.elapsedMs)),
                style = MaterialTheme.typography.labelMedium.withTabularFigures(),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatItem(label = stringResource(R.string.ping_stat_sent), value = "${state.totalSent}")
                StatItem(label = stringResource(R.string.ping_stat_recv), value = "${state.totalReceived}")
                StatItem(
                    label = stringResource(R.string.ping_stat_loss),
                    value = "%.0f%%".format(state.summary?.lossPercent ?: 0f),
                )
                StatItem(
                    label = stringResource(R.string.ping_stat_avg),
                    value = "%.1f ms".format(state.summary?.avgMs ?: 0f),
                )
            }
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}

/** What the chart shows, for a screen reader: replies received, timeouts, and pause gaps. Each slot counts once. */
internal data class ChartSummary(val replies: Int, val timeouts: Int, val pauses: Int)

internal fun chartSummary(slots: List<PingResult?>): ChartSummary = ChartSummary(
    replies = slots.count { it != null && !it.isTimeout },
    timeouts = slots.count { it?.isTimeout == true },
    pauses = slots.count { it == null },
)

@Composable
private fun LatencyBarChart(
    slots: List<PingResult?>,
    modifier: Modifier = Modifier,
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val timeoutColor = MaterialTheme.colorScheme.error

    Canvas(modifier = modifier) {
        val maxLatency = slots.mapNotNull { it?.latencyMs }.maxOrNull() ?: return@Canvas
        if (maxLatency <= 0f) return@Canvas

        val barWidth = size.width / slots.size.coerceAtLeast(1)
        val padding = 2.dp.toPx()

        slots.forEachIndexed { index, result ->
            if (result == null) return@forEachIndexed
            val latency = result.latencyMs
            val barHeight = if (latency != null) {
                (latency / maxLatency) * size.height
            } else {
                size.height
            }
            val color = if (latency != null) accentColor else timeoutColor

            drawRect(
                color = color,
                topLeft = Offset(
                    x = index * barWidth + padding,
                    y = size.height - barHeight,
                ),
                size = androidx.compose.ui.geometry.Size(
                    width = (barWidth - padding * 2).coerceAtLeast(1f),
                    height = barHeight,
                ),
            )
        }
    }
}

@Composable
private fun SummaryCard(
    summary: PingSummary,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.ping_label_summary),
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatItem(label = stringResource(R.string.ping_stat_sent), value = "${summary.transmitted}")
                StatItem(label = stringResource(R.string.ping_stat_recv), value = "${summary.received}")
                StatItem(label = stringResource(R.string.ping_stat_loss), value = "%.1f%%".format(summary.lossPercent))
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatItem(label = stringResource(R.string.ping_stat_min), value = "%.1f ms".format(summary.minMs))
                StatItem(label = stringResource(R.string.ping_stat_avg), value = "%.1f ms".format(summary.avgMs))
                StatItem(label = stringResource(R.string.ping_stat_max), value = "%.1f ms".format(summary.maxMs))
                StatItem(label = stringResource(R.string.ping_stat_jitter), value = "%.1f ms".format(summary.jitterMs))
            }
        }
    }
}

@Composable
private fun ResultRow(
    result: PingResult,
    recovery: Recovery?,
    modifier: Modifier = Modifier,
) {
    val technical = MaterialTheme.typography.bodySmall.copy(fontFamily = MaterialTheme.typography.labelSmall.fontFamily)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        recovery?.let {
            Text(
                text = stringResource(recoveryLabel(it)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "seq=${result.sequenceNumber}", style = technical)
            if (result.isTimeout) {
                Text(
                    text = stringResource(timeoutLabel(result.evidence)),
                    // Prose, not a technical value: Inter, not the mono face.
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                Row {
                    result.ttl?.let { ttl ->
                        Text(text = "ttl=$ttl", style = technical, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Text(
                        text = "%.1f ms".format(result.latencyMs ?: 0f),
                        style = technical,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PauseRow(durationMs: Long?, modifier: Modifier = Modifier) {
    Text(
        text = when {
            durationMs == null -> stringResource(R.string.ping_unsampled_paused)
            durationMs < 1000 -> stringResource(R.string.ping_unsampled_ended_brief)
            else -> stringResource(R.string.ping_unsampled_ended, formatElapsed(durationMs))
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            // Announces the pause and, when its text changes, the resume, without taking focus.
            .semantics { liveRegion = LiveRegionMode.Polite }
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
    )
}
