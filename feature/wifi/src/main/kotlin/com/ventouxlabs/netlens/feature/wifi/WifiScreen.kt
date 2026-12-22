package com.ventouxlabs.netlens.feature.wifi

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NetworkWifi
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.PermissionStatus
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.rememberPermissionGate
import com.ventouxlabs.netlens.core.ui.R as UiR
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelRater
import com.ventouxlabs.netlens.feature.wifi.model.ConnectedWifiInfo
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.WifiTab
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import com.ventouxlabs.netlens.feature.wifi.ui.ChannelGraph
import com.ventouxlabs.netlens.feature.wifi.ui.ChannelRatingCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WifiScreen(
    onBack: () -> Unit = {},
    viewModel: WifiViewModel = hiltViewModel(),
    surveyViewModel: WifiSurveyViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val surveyState by surveyViewModel.state.collectAsStateWithLifecycle()

    val view = LocalView.current
    RefreshAnnouncer(state, view::announceForAccessibility)

    // Sampling follows the screen, not the ViewModel: viewModelScope survives backgrounding, so
    // without this the survey keeps polling the radio while the user is in another app.
    val context = LocalContext.current
    // ON_STOP cannot distinguish a fold from the user leaving — isChangingConfigurations was tried
    // and reports false for a fold on a real foldable. So the screen reports the stop plainly and
    // the ViewModel decides on resume, using the elapsed gap, whether the burst still means one
    // spot. That also keeps the decision in code a unit test can reach.
    LifecycleStartEffect(surveyViewModel) {
        surveyViewModel.onScreenStarted()
        onStopOrDispose { surveyViewModel.onScreenStopped() }
    }
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()

    // Freeze only the previewed rows. A refresh must not change what Copy or Share sends.
    var networkPreview by remember { mutableStateOf<String?>(null) }
    networkPreview?.let { csv ->
        WifiReportDialog(stringResource(R.string.wifi_csv_title), csv) { networkPreview = null }
    }

    val gate = rememberPermissionGate(Manifest.permission.ACCESS_FINE_LOCATION) { granted ->
        viewModel.onPermissionResult(granted)
    }
    // Also fires on return from the app settings, where the grant may have changed.
    LaunchedEffect(gate.status) {
        if (gate.status == PermissionStatus.GRANTED) {
            viewModel.onPermissionResult(true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.wifi_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.wifi_navigate_back),
                        )
                    }
                },
                actions = {
                    // Each tab exports what it is showing, so the copy/share buttons act on the
                    // survey when the survey is on screen rather than always on the scan list.
                    val exportable = when (state.selectedTab) {
                        WifiTab.NETWORKS -> state.networks.isNotEmpty()
                        WifiTab.SURVEY -> surveyState.points.isNotEmpty()
                    }
                    val exportTitle = stringResource(
                        when (state.selectedTab) {
                            WifiTab.NETWORKS -> R.string.wifi_title
                            WifiTab.SURVEY -> R.string.wifi_export_survey_title
                        },
                    )
                    val shareSubject = stringResource(R.string.wifi_export_share_subject, exportTitle)
                    val networkLabels = wifiExportLabels()
                    val surveyLabels = surveyExportLabels()
                    val buildExport: () -> String = when (state.selectedTab) {
                        WifiTab.NETWORKS -> ({ viewModel.buildExportText(networkLabels) })
                        WifiTab.SURVEY -> ({ surveyViewModel.buildExportText(surveyLabels) })
                    }
                    if (state.selectedTab == WifiTab.NETWORKS && exportable && state.permissionGranted) {
                        TextButton(onClick = { networkPreview = networkCsv(state) }) {
                            Text(stringResource(R.string.wifi_csv_button))
                        }
                    }
                    ResultActions(
                        hasResults = exportable,
                        isPro = isPro,
                        onCopy = { ResultExporter.copyToClipboard(context, exportTitle, buildExport()) },
                        copyContentDescription = stringResource(R.string.wifi_cd_copy_results),
                        onShare = { ResultExporter.shareAsText(context, shareSubject, buildExport()) },
                        shareContentDescription = stringResource(R.string.wifi_cd_share),
                    )
                },
            )
        },
        floatingActionButton = {
            // The survey drives its own sampling loop; a scan FAB there would be a second,
            // conflicting way to start measuring.
            if (state.permissionGranted && state.selectedTab == WifiTab.NETWORKS) {
                FloatingActionButton(
                    onClick = { viewModel.startScan() },
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.wifi_scan_button),
                    )
                }
            }
        },
    ) { innerPadding ->
        if (!state.permissionGranted) {
            PermissionRationale(
                blocked = gate.status == PermissionStatus.BLOCKED,
                onRequestPermission = gate.request,
                onOpenSettings = gate.openSettings,
                modifier = Modifier.padding(innerPadding),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                TabRow(selectedTabIndex = state.selectedTab.ordinal) {
                    Tab(
                        selected = state.selectedTab == WifiTab.NETWORKS,
                        onClick = { viewModel.onTabSelected(WifiTab.NETWORKS) },
                        text = { Text(stringResource(R.string.wifi_tab_networks)) },
                    )
                    Tab(
                        selected = state.selectedTab == WifiTab.SURVEY,
                        onClick = { viewModel.onTabSelected(WifiTab.SURVEY) },
                        text = { Text(stringResource(R.string.wifi_tab_survey)) },
                    )
                }
                when (state.selectedTab) {
                    WifiTab.NETWORKS -> {
                        // Recompute the band filter only when the network set or selected band
                        // changes, not on every recomposition — an unremembered new List forced
                        // ChannelGraph's heavy Canvas redraw even when the data was identical.
                        val filteredNetworks = remember(state.networks, state.selectedBand) {
                            viewModel.filteredNetworks()
                        }
                        WifiContent(
                            state = state,
                            filteredNetworks = filteredNetworks,
                            onBandSelected = viewModel::onBandSelected,
                            isPro = isPro,
                            onRetry = viewModel::startScan,
                        )
                    }
                    WifiTab.SURVEY -> WifiSurveyTab(
                        state = surveyState,
                        onStartSurvey = surveyViewModel::startSurvey,
                        onStopSurvey = surveyViewModel::stopSurvey,
                        onLabelChanged = surveyViewModel::onLabelChanged,
                        onCapturePoint = surveyViewModel::capturePoint,
                        onCancelCapture = surveyViewModel::cancelCapture,
                        onDeletePoint = surveyViewModel::deletePoint,
                        onSelectSession = surveyViewModel::selectSession,
                        onDeleteSession = surveyViewModel::deleteSession,
                        onToggleSort = surveyViewModel::toggleSortWorstFirst,
                        onCompareSurveys = surveyViewModel::compareSavedSurveys,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRationale(
    blocked: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            Icon(
                imageVector = Icons.Default.NetworkWifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(48.dp).width(48.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.wifi_permission_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.wifi_permission_rationale),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (blocked) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(UiR.string.permission_blocked_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = if (blocked) onOpenSettings else onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    stringResource(
                        if (blocked) UiR.string.permission_open_settings else R.string.wifi_permission_grant,
                    ),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WifiContent(
    state: WifiUiState,
    filteredNetworks: List<WifiNetwork>,
    onBandSelected: (WifiBand) -> Unit,
    isPro: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        if (state.isScanning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        ScanStatus(
            state = state,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        state.connectedInfo?.let { info ->
            ConnectedInfoCard(
                info = info,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        if (state.networks.isNotEmpty()) {
            BandSelector(
                selectedBand = state.selectedBand,
                onBandSelected = onBandSelected,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            if (isPro) {
                ChannelGraph(
                    networks = filteredNetworks,
                    connectedBssid = state.connectedInfo?.bssid,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.wifi_networks_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SuggestionChip(
                onClick = {},
                label = { Text("${filteredNetworks.size}") },
            )
        }

        if (filteredNetworks.isEmpty() && !state.isScanning) {
            EmptyState(
                hasNetworks = state.networks.isNotEmpty(),
                onRetry = onRetry,
            )
        } else {
            val rating = remember(filteredNetworks, state.selectedBand, isPro) {
                if (isPro) ChannelRater.rate(filteredNetworks, state.selectedBand) else null
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                // Scrolls with the list: above it, the card would leave no room for the networks.
                if (rating != null) {
                    item(key = "channel-rating") {
                        ChannelRatingCard(
                            rating = rating,
                            captured = captureTimeText(state.capturedAtMs),
                            isEarlierResults = state.showsEarlierResults,
                        )
                    }
                } else if (isPro && state.selectedBand == WifiBand.ALL && filteredNetworks.isNotEmpty()) {
                    item(key = "channel-rating-hint") {
                        Text(
                            text = stringResource(R.string.wifi_rating_pick_band),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(
                    items = filteredNetworks,
                    key = { it.bssid },
                ) { network ->
                    NetworkCard(
                        network = network,
                        isConnected = network.bssid == state.connectedInfo?.bssid,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    hasNetworks: Boolean,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        // Scrolls because the status lines and connected card can leave very little height.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 32.dp),
        ) {
            Text(
                text = stringResource(
                    if (hasNetworks) R.string.wifi_no_networks_on_band else R.string.wifi_no_networks,
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasNetworks) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.wifi_no_networks_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onRetry) {
                    Text(stringResource(R.string.wifi_try_again))
                }
            }
        }
    }
}

@Composable
private fun ConnectedInfoCard(
    info: ConnectedWifiInfo,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SignalWifi4Bar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = displaySsid(info.ssid),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatItem(
                    label = stringResource(R.string.wifi_signal_label),
                    value = "${info.rssi} dBm",
                )
                StatItem(
                    label = stringResource(R.string.wifi_speed_label),
                    value = "${info.linkSpeedMbps} Mbps",
                )
                StatItem(
                    label = stringResource(R.string.wifi_frequency_label),
                    value = "${info.frequency} MHz",
                )
            }
            info.ipAddress?.let { ip ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${stringResource(R.string.wifi_ip_label)}: $ip",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun StatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BandSelector(
    selectedBand: WifiBand,
    onBandSelected: (WifiBand) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        WifiBand.entries.forEachIndexed { index, band ->
            SegmentedButton(
                selected = selectedBand == band,
                onClick = { onBandSelected(band) },
                shape = SegmentedButtonDefaults.itemShape(index, WifiBand.entries.size),
            ) {
                Text(band.label)
            }
        }
    }
}

@Composable
private fun NetworkCard(
    network: WifiNetwork,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isConnected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (network.level > -70) {
                    Icons.Default.SignalWifi4Bar
                } else {
                    Icons.Default.SignalWifiOff
                },
                contentDescription = null,
                tint = signalColor(network.level),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displaySsid(network.ssid),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Ch ${network.channelNumber} · ${network.frequency} MHz · ${network.security}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "${network.level} dBm",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                fontWeight = FontWeight.Bold,
                color = signalColor(network.level),
            )
        }
    }
}

/** SSIDs are chosen by whoever runs the access point; a hidden or invisible one is named as such. */
@Composable
private fun displaySsid(ssid: String): String =
    DisplayText.flatten(ssid) ?: stringResource(R.string.wifi_hidden_ssid)

@Composable
private fun signalColor(level: Int): androidx.compose.ui.graphics.Color {
    return when {
        level >= -50 -> MaterialTheme.colorScheme.primary
        level >= -70 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
}
