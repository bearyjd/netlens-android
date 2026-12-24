package com.ventouxlabs.netlens.feature.traceroute

import com.ventouxlabs.netlens.core.ui.R as CoreUiR
import com.ventouxlabs.netlens.core.ui.IpVersionChips
import com.ventouxlabs.netlens.core.network.parseIpLiteral
import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.feature.traceroute.engine.isValidTracerouteHost
import com.ventouxlabs.netlens.core.network.HostName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
import com.ventouxlabs.netlens.core.ui.swipeToFillSuggestion
import com.ventouxlabs.netlens.feature.traceroute.engine.addressesToPing
import com.ventouxlabs.netlens.feature.traceroute.engine.isPingable
import com.ventouxlabs.netlens.feature.traceroute.engine.routeProbes
import com.ventouxlabs.netlens.feature.traceroute.model.HopAnomaly
import com.ventouxlabs.netlens.feature.traceroute.model.HopLocation
import com.ventouxlabs.netlens.feature.traceroute.model.HopStats
import com.ventouxlabs.netlens.feature.traceroute.model.LaterAddress
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_HOP
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_LATER_ADDRESSES_PER_TRACE
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_ROUNDS
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracerouteScreen(
    takeRun: (String) -> String? = { null },
    onBack: () -> Unit = {},
    initialHost: String? = null,
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    viewModel: TracerouteViewModel = hiltViewModel(),
    savedTargetsViewModel: SavedTracerouteTargetsViewModel = hiltViewModel(),
    suggestionsViewModel: TracerouteSuggestionsViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialHost) {
        if (initialHost != null) {
            viewModel.applyInitialHost(initialHost)
            if (takeRun(initialHost) != null) viewModel.runTarget(initialHost)
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saved by savedTargetsViewModel.state.collectAsStateWithLifecycle()
    val suggestionSources by suggestionsViewModel.sources.collectAsStateWithLifecycle()
    // Coming back to the screen and the end of a run are the moments the network is likely to have
    // changed, and a gateway chip from the previous network would point at the wrong router.
    LifecycleResumeEffect(state.isBusy) {
        suggestionsViewModel.refreshGateway()
        onPauseOrDispose {}
    }
    var showSaved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showSaved) {
        if (showSaved) savedTargetsViewModel.refresh()
    }
    if (showSaved) {
        SavedTracerouteTargetsDialog(
            state = saved,
            canOpen = !state.isBusy,
            onRun = { id ->
                val host = savedTargetsViewModel.targetToOpen(id)
                if (host != null && viewModel.runTarget(host)) showSaved = false
            },
            onOpen = { id ->
                val host = savedTargetsViewModel.targetToOpen(id)
                if (host != null && viewModel.openTarget(host)) showSaved = false
            },
            onRemove = savedTargetsViewModel::remove,
            onRetry = savedTargetsViewModel::refresh,
            onDismiss = { showSaved = false },
        )
    }
    if (saved.draft != null) {
        SaveTracerouteTargetDialog(
            state = saved,
            onSave = savedTargetsViewModel::save,
            onDismiss = savedTargetsViewModel::dismissSave,
        )
    }
    val context = LocalContext.current
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.traceroute_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                actions = {
                    state.completedHost?.let { host ->
                        IconButton(onClick = { savedTargetsViewModel.beginSave(host) }) {
                            Icon(Icons.Default.BookmarkAdd, stringResource(R.string.traceroute_save_target))
                        }
                    }
                    IconButton(onClick = { showSaved = true }) {
                        Icon(Icons.Default.Bookmark, stringResource(R.string.traceroute_saved_targets))
                    }
                    ResultActions(
                        hasResults = state.hops.isNotEmpty(),
                        isPro = isPro,
                        onCopy = { ResultExporter.copyToClipboard(context, "Traceroute", viewModel.buildExportText()) },
                        copyContentDescription = stringResource(R.string.traceroute_cd_copy_results),
                        onShare = { ResultExporter.shareAsText(context, "Traceroute Results", viewModel.buildExportText()) },
                        shareContentDescription = stringResource(R.string.traceroute_cd_share),
                    )
                },
            )
        },
    ) { innerPadding ->
        TracerouteContent(
            state = state,
            onHostChange = viewModel::onHostChange,
            onStartTrace = viewModel::startTrace,
            onStopTrace = viewModel::stopTrace,
            onMeasure = viewModel::measureHops,
            onIpVersionChange = viewModel::onIpVersionChange,
            onNavigateToTool = onNavigateToTool,
            suggestions = suggestionSources,
            onRecheckLocalNetwork = viewModel::refreshLocalNetworkAccess,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

@Composable
// `internal`, not `private`: the composition smoke tests render this directly.
// Still module-scoped — nothing is exposed outside :feature:traceroute.
internal fun TracerouteContent(
    state: TracerouteUiState,
    onHostChange: (String) -> Unit,
    onStartTrace: (String) -> Unit,
    onStopTrace: () -> Unit,
    onNavigateToTool: (String, String) -> Unit,
    onRecheckLocalNetwork: () -> Unit,
    modifier: Modifier = Modifier,
    onMeasure: () -> Unit = {},
    onIpVersionChange: (IpVersion) -> Unit = {},
    suggestions: HostSuggestionSources = HostSuggestionSources(),
) {
    val listState = rememberLazyListState()
    val maxRtt = state.hops.maxOfOrNull { it.rttMs.firstOrNull() ?: 0f } ?: 1f

    LaunchedEffect(state.hops.size) {
        if (state.hops.isNotEmpty()) {
            listState.animateScrollToItem(state.hops.lastIndex)
        }
    }

    // The notice re-reads access itself, but a public route with left-out hops does not show it.
    if (state.blockedHops.isNotEmpty()) {
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onRecheckLocalNetwork() }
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
                label = { Text(stringResource(R.string.traceroute_label_host)) },
                placeholder = { Text(stringResource(R.string.traceroute_hint_host)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .weight(1f)
                    .swipeToFillSuggestion(
                        suggestion = stringResource(R.string.traceroute_suggestion_host),
                        enabled = state.host.isEmpty(),
                        actionLabel = stringResource(
                            R.string.traceroute_action_use_example,
                            stringResource(R.string.traceroute_suggestion_host),
                        ),
                        onFill = onHostChange,
                    ),
            )
        }

        // Fills the field and nothing more: a tap never starts a trace.
        val chips = remember(suggestions, state.host) { orderHostSuggestions(suggestions, state.host) }
        Spacer(modifier = Modifier.height(8.dp))
        // Disabled, not removed, during a trace or a hop measurement: removing the row would move
        // the controls under it, and a tap would change the host mid-run.
        HostSuggestionChips(
            suggestions = chips,
            onPaste = { raw ->
                val host = HostName.fromClipboard(raw)?.takeIf(::isValidTracerouteHost)
                if (host != null) onHostChange(host)
                host != null
            },
            onPick = { onHostChange(it.host) },
            enabled = !state.isBusy && !state.isMeasuring,
        )

        Spacer(modifier = Modifier.height(8.dp))
        // An address already says which version it is.
        IpVersionChips(
            selected = state.ipVersion,
            onSelect = onIpVersionChange,
            enabled = !state.isBusy && !state.isMeasuring && parseIpLiteral(state.host.trim()) == null,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    // Another refused run shows the same notice, which may be scrolled out of view.
                    scope.launch { blockedScroll.scrollTo(0) }
                    onStartTrace(state.host)
                },
                enabled = state.host.isNotBlank() && !state.isTracing && !state.isMeasuring,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.traceroute_button_trace))
            }

            if (state.isTracing) {
                OutlinedButton(
                    onClick = onStopTrace,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.traceroute_button_stop))
                }
            }
        }

        if (state.isTracing) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.completedHost != null && state.hops.isNotEmpty() && !state.vpnAnswering) {
            val canMeasure = remember(state.hops) {
                addressesToPing(state.hops).isNotEmpty() || routeProbes(state.hops).isNotEmpty()
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onMeasure,
                enabled = !state.isBusy && !state.isMeasuring && state.rounds < MAX_ROUNDS && canMeasure,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.traceroute_button_measure))
            }
            if (state.isMeasuring) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.isMeasuring || state.rounds > 0) {
                Text(
                    text = if (state.isMeasuring) {
                        stringResource(R.string.traceroute_measure_progress, state.rounds + 1, MAX_ROUNDS)
                    } else {
                        stringResource(R.string.traceroute_measure_rounds, state.rounds, MAX_ROUNDS)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.traceroute_measure_note,
                        MAX_LATER_ADDRESSES_PER_HOP,
                        MAX_LATER_ADDRESSES_PER_TRACE,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.isGeoLoading) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.traceroute_geo_loading),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.error?.let { error ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        state.noAddressFor?.let { version ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    if (version == IpVersion.IPV6) CoreUiR.string.ip_version_no_ipv6 else CoreUiR.string.ip_version_no_ipv4,
                ),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (state.pingFailed) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.traceroute_error_ping_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (state.vpnAnswering) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.traceroute_blocked_vpn),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (!state.localNetworkBlocked) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(state.hops, key = { it.hopNumber }) { hop ->
                    HopRow(
                        hop = hop,
                        maxRtt = maxRtt,
                        measured = state.rounds > 0,
                        blockedHops = state.blockedHops,
                        accessRestored = state.localAccessRestored,
                        onNavigateToTool = onNavigateToTool,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HopRow(
    hop: TracerouteHop,
    maxRtt: Float,
    measured: Boolean,
    blockedHops: Set<String>,
    accessRestored: Boolean,
    onNavigateToTool: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasAnomaly = hop.anomalies.isNotEmpty()
    val containerColor = when {
        hop.isTimeout -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
        hasAnomaly -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Column(modifier = modifier) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = containerColor),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "%2d".format(hop.hopNumber),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                        ),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(28.dp),
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    if (hop.isTimeout) {
                        Text(
                            text = "*  *  *",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                            ),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = hop.ip ?: "*",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                                ),
                            )
                            if (hop.isUnreachable) {
                                Text(
                                    text = stringResource(R.string.traceroute_hop_unreachable),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            hop.stats?.let { stats -> HopStatsText(stats) }
                            if (measured && hop.ip != null) NotMeasuredText(hop.ip, blockedHops, accessRestored)
                            hop.location?.let { loc -> HopLocationRow(loc) }
                        }

                        hop.rttMs.firstOrNull()?.let { rtt ->
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "%.1f ms".format(rtt),
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                                    ),
                                    fontWeight = FontWeight.Medium,
                                    color = rttColor(rtt),
                                )
                                if (maxRtt > 0f) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    LatencyBar(
                                        fraction = (rtt / maxRtt).coerceIn(0f, 1f),
                                        rtt = rtt,
                                    )
                                }
                            }
                        }
                    }
                }

                // Outside the branch above: a hop that timed out in the trace can answer in a round.
                hop.laterAddresses.forEach { later -> LaterAddressBlock(later, blockedHops, accessRestored) }

                if (hop.anomalies.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(start = 40.dp),
                    ) {
                        hop.anomalies.forEach { anomaly ->
                            AnomalyBadge(anomaly)
                        }
                    }
                }
            }
        }

        if (!hop.isTimeout && hop.ip != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 40.dp, top = 2.dp, bottom = 4.dp),
            ) {
                AssistChip(
                    onClick = { onNavigateToTool("ping", hop.ip) },
                    label = { Text(stringResource(R.string.traceroute_action_ping)) },
                )
                AssistChip(
                    onClick = { onNavigateToTool("whois", hop.ip) },
                    label = { Text(stringResource(R.string.traceroute_action_whois)) },
                )
            }
        }
    }
}

@Composable
private fun LaterAddressBlock(later: LaterAddress, blockedHops: Set<String>, accessRestored: Boolean) {
    Column(modifier = Modifier.padding(start = 40.dp, top = 6.dp)) {
        Text(
            text = stringResource(R.string.traceroute_hop_later_address),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = later.ip,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
            ),
        )
        later.stats?.let { HopStatsText(it) }
        NotMeasuredText(later.ip, blockedHops, accessRestored)
        later.location?.let { HopLocationRow(it) }
    }
}

@Composable
private fun NotMeasuredText(ip: String, blockedHops: Set<String>, accessRestored: Boolean) {
    val reason = when {
        !isPingable(ip) -> R.string.traceroute_hop_not_measured
        ip in blockedHops && accessRestored -> R.string.traceroute_hop_not_measured_restored
        ip in blockedHops -> R.string.traceroute_hop_not_measured_blocked
        else -> return
    }
    Text(
        text = stringResource(reason),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun HopLocationRow(loc: HopLocation) {
    val locationText = listOfNotNull(
        loc.city.ifEmpty { null },
        loc.country.ifEmpty { null },
    ).joinToString(", ")
    if (locationText.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Place,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = locationText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (loc.org.isNotEmpty()) {
                Text(
                    text = " · ${loc.org}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@Composable
private fun HopStatsText(stats: HopStats) {
    // Same treatment as the hop address and RTT text: the numbers are technical values.
    val style = MaterialTheme.typography.bodySmall.copy(
        fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
    )
    Text(
        text = stringResource(R.string.traceroute_hop_stats, stats.sent, stats.received, stats.lossPercent),
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val min = stats.minMs
    val avg = stats.avgMs
    val max = stats.maxMs
    Text(
        text = if (min == null || avg == null || max == null) {
            stringResource(R.string.traceroute_hop_stats_no_reply)
        } else {
            stringResource(
                R.string.traceroute_hop_stats_times,
                "%.1f".format(Locale.ROOT, min),
                "%.1f".format(Locale.ROOT, avg),
                "%.1f".format(Locale.ROOT, max),
            )
        },
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun LatencyBar(fraction: Float, rtt: Float) {
    Box(
        modifier = Modifier
            .width(60.dp)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(rttColor(rtt)),
        )
    }
}

@Composable
private fun AnomalyBadge(anomaly: HopAnomaly) {
    val (icon, label, color) = when (anomaly) {
        HopAnomaly.LatencySpike -> Triple(
            Icons.AutoMirrored.Filled.TrendingUp,
            stringResource(R.string.traceroute_anomaly_latency_spike),
            MaterialTheme.colorScheme.error,
        )
        HopAnomaly.GeoJump -> Triple(
            Icons.Default.Place,
            stringResource(R.string.traceroute_anomaly_geo_jump),
            MaterialTheme.colorScheme.tertiary,
        )
        HopAnomaly.ConsecutiveTimeout -> Triple(
            Icons.Default.Warning,
            stringResource(R.string.traceroute_anomaly_timeout),
            MaterialTheme.colorScheme.error,
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = color,
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

@Composable
private fun rttColor(rtt: Float) = when {
    rtt < 50f -> MaterialTheme.colorScheme.primary
    rtt < 150f -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.error
}
