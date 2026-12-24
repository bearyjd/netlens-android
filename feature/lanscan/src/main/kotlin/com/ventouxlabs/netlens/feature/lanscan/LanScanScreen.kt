package com.ventouxlabs.netlens.feature.lanscan

import android.Manifest
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.OutlinedButton
import com.ventouxlabs.netlens.feature.lanscan.model.LocationStatus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.feature.lanscan.model.DeviceSortField
import com.ventouxlabs.netlens.feature.lanscan.model.EmptyScanReason
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.PermissionStatus
import com.ventouxlabs.netlens.core.ui.rememberPermissionGate
import com.ventouxlabs.netlens.core.ui.swipeToFillSuggestion
import com.ventouxlabs.netlens.core.scan.model.DiscoveryMethod
import com.ventouxlabs.netlens.feature.lanscan.model.HostDetailState
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanTab
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanHistoryUiModel
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanUiState
import com.ventouxlabs.netlens.feature.lanscan.model.ScanRangeMode
import com.ventouxlabs.netlens.core.scan.engine.ServiceIntentLauncher
import com.ventouxlabs.netlens.core.scan.model.ServiceLaunch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanScanScreen(
    onBack: () -> Unit = {},
    initialCidr: String? = null,
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    viewModel: LanScanViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialCidr) {
        if (initialCidr != null) viewModel.prefillCidr(initialCidr)
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val hostDetail by viewModel.hostDetail.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshSuggestedNetworks() }

    // Location is optional scan metadata, so it is asked for only when the user taps "Use my location".
    // When Android no longer shows the dialog the tap still runs the capture, which reports "unavailable"
    // and offers manual entry.
    val locationGate = rememberPermissionGate(Manifest.permission.ACCESS_FINE_LOCATION) { granted ->
        if (granted) viewModel.captureLocation()
    }

    LanScanContent(
        onBack = onBack,
        uiState = uiState,
        sortOrder = sortOrder,
        hostDetail = hostDetail,
        onStartScan = { viewModel.startScan(viewModel.resolveScanCoordinates()) },
        onCancelScan = viewModel::cancelScan,
        onSortOrderChange = viewModel::setSortOrder,
        onRangeModeChanged = viewModel::onRangeModeChanged,
        onCustomRangeChanged = viewModel::onCustomRangeChanged,
        onManualLatitudeChanged = viewModel::onManualLatitudeChanged,
        onManualLongitudeChanged = viewModel::onManualLongitudeChanged,
        onCaptureLocation = {
            if (locationGate.status == PermissionStatus.REQUESTABLE) {
                locationGate.request()
            } else {
                viewModel.captureLocation()
            }
        },
        onClearLocation = viewModel::clearCapturedLocation,
        onShowManualEntry = viewModel::showManualLocationEntry,
        onDeviceClick = viewModel::selectDevice,
        onDismissDetail = viewModel::dismissDetail,
        onScanHostPorts = viewModel::scanHostPorts,
        onCancelHostScan = viewModel::cancelHostScan,
        onTabSelected = viewModel::selectTab,
        onScanWithCidr = { cidr ->
            viewModel.startScanWithCidr(cidr, viewModel.resolveScanCoordinates())
        },
        onSmartScan = { cidr ->
            viewModel.startSmartScan(cidr, viewModel.resolveScanCoordinates())
        },
        onClearHistory = viewModel::clearHistory,
        onSaveEventToInventory = viewModel::saveEventToInventory,
        onCopyEvent = { event -> ResultExporter.copyToClipboard(context, "LAN Scan Event", viewModel.buildEventExportText(event)) },
        onShareEvent = if (isPro) {
            { event -> ResultExporter.shareAsText(context, "LAN Scan Event", viewModel.buildEventExportText(event)) }
        } else null,
        onCopySavedInventory = { inventory -> ResultExporter.copyToClipboard(context, inventory.name, viewModel.buildInventoryExportText(inventory)) },
        onShareSavedInventory = if (isPro) {
            { inventory -> ResultExporter.shareAsText(context, inventory.name, viewModel.buildInventoryExportText(inventory)) }
        } else null,
        onDeleteSavedInventory = viewModel::deleteSavedInventory,
        onNavigateToTool = onNavigateToTool,
        onOpenService = { launch ->
            // Toast rather than a snackbar: the host sheet covers the Scaffold, so a snackbar
            // would land behind it.
            if (!ServiceIntentLauncher.launch(context, launch)) {
                Toast.makeText(
                    context,
                    context.getString(R.string.lanscan_service_no_handler, launch.uri),
                    Toast.LENGTH_LONG,
                ).show()
            }
        },
        onCopyResults = {
            ResultExporter.copyToClipboard(context, "LAN Scan", viewModel.buildExportText())
        },
        onShareResults = if (isPro) {
            { ResultExporter.shareAsText(context, "LAN Scan Results", viewModel.buildExportText()) }
        } else {
            null
        },
        onShareJson = if (isPro) {
            { ResultExporter.shareAsText(context, "Host Scan JSON", viewModel.buildHostScanJson()) }
        } else {
            null
        },
        onToggleKnown = viewModel::toggleKnown,
        onDeleteDevice = viewModel::deleteDevice,
        onClearInventory = viewModel::clearInventory,
        onInventorySearchChanged = viewModel::setInventorySearchQuery,
        onInventorySortFieldChanged = viewModel::setInventorySortField,
        onToggleInventorySortOrder = viewModel::toggleInventorySortOrder,
        onRecheckLocalNetwork = viewModel::refreshLocalNetworkAccess,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanScanContent(
    onBack: () -> Unit,
    uiState: LanScanUiState,
    sortOrder: SortOrder,
    hostDetail: HostDetailState?,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onSortOrderChange: (SortOrder) -> Unit,
    onRangeModeChanged: (ScanRangeMode) -> Unit,
    onCustomRangeChanged: (String) -> Unit,
    onManualLatitudeChanged: (String) -> Unit,
    onManualLongitudeChanged: (String) -> Unit,
    onCaptureLocation: () -> Unit,
    onClearLocation: () -> Unit,
    onShowManualEntry: () -> Unit,
    onDeviceClick: (LanDevice) -> Unit,
    onDismissDetail: () -> Unit,
    onScanHostPorts: (List<Int>) -> Unit,
    onCancelHostScan: () -> Unit,
    onTabSelected: (LanScanTab) -> Unit,
    onScanWithCidr: (String) -> Unit,
    onSmartScan: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSaveEventToInventory: (LanScanHistoryUiModel) -> Unit = {},
    onCopyEvent: (LanScanHistoryUiModel) -> Unit = {},
    onShareEvent: ((LanScanHistoryUiModel) -> Unit)? = null,
    onCopySavedInventory: (com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry) -> Unit = {},
    onShareSavedInventory: ((com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry) -> Unit)? = null,
    onDeleteSavedInventory: (Long) -> Unit = {},
    onNavigateToTool: (String, String) -> Unit,
    onOpenService: (ServiceLaunch) -> Unit = {},
    onCopyResults: () -> Unit = {},
    onShareResults: (() -> Unit)? = null,
    onShareJson: (() -> Unit)? = null,
    onToggleKnown: (Long) -> Unit = {},
    onDeleteDevice: (Long) -> Unit = {},
    onClearInventory: () -> Unit = {},
    onInventorySearchChanged: (String) -> Unit = {},
    onInventorySortFieldChanged: (DeviceSortField) -> Unit = {},
    onToggleInventorySortOrder: () -> Unit = {},
    onRecheckLocalNetwork: () -> Unit = {},
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    val showCustomField = uiState.rangeMode == ScanRangeMode.CUSTOM

    if (hostDetail != null) {
        HostDetailSheet(
            state = hostDetail,
            onDismiss = onDismissDetail,
            onScanPorts = onScanHostPorts,
            onCancelScan = onCancelHostScan,
            onNavigateToTool = onNavigateToTool,
            onShareJson = onShareJson,
            onOpenService = onOpenService,
            onRecheckLocalNetwork = onRecheckLocalNetwork,
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lanscan_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                actions = {
                    if (uiState.selectedTab == LanScanTab.SCAN && uiState.devices.isNotEmpty()) {
                        IconButton(onClick = onCopyResults) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.lanscan_cd_copy_results))
                        }
                        if (onShareResults != null) IconButton(onClick = onShareResults) {
                            Icon(Icons.Default.Share, contentDescription = stringResource(R.string.lanscan_cd_share))
                        }
                    }
                    if (uiState.selectedTab == LanScanTab.SCAN) {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Sort,
                                contentDescription = stringResource(R.string.lanscan_cd_sort),
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.lanscan_sort_by_ip)) },
                                onClick = {
                                    onSortOrderChange(SortOrder.IP)
                                    sortMenuExpanded = false
                                },
                                trailingIcon = if (sortOrder == SortOrder.IP) {
                                    { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.lanscan_sort_by_latency)) },
                                onClick = {
                                    onSortOrderChange(SortOrder.LATENCY)
                                    sortMenuExpanded = false
                                },
                                trailingIcon = if (sortOrder == SortOrder.LATENCY) {
                                    { Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (uiState.selectedTab == LanScanTab.SCAN) {
                FloatingActionButton(
                    onClick = {
                        if (uiState.isScanning) {
                            onCancelScan()
                        } else if (uiState.rangeMode != ScanRangeMode.CUSTOM || uiState.customRange.isNotBlank()) {
                            onStartScan()
                        }
                    },
                ) {
                    Icon(
                        imageVector = if (uiState.isScanning) {
                            Icons.Default.Close
                        } else {
                            Icons.Default.Search
                        },
                        contentDescription = if (uiState.isScanning) stringResource(R.string.lanscan_cd_stop_scan) else stringResource(R.string.lanscan_cd_start_scan),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(
                selectedTabIndex = uiState.selectedTab.ordinal,
            ) {
                // TabRow splits its width equally, so each of the four tabs gets ~1/4 of the
                // screen — about 270dp on a Pixel Fold's 1080px cover display. "Inventory" does
                // not fit that at Tab's default titleSmall: it wrapped mid-word to a second line
                // ("Inventor" / "y"), and softWrap = false alone only turned the wrap into a
                // clipped descender. labelMedium is the smallest step that fits the longest
                // label at the narrowest width we support, and it keeps TabRow's equal
                // distribution on both displays — ScrollableTabRow would fix the narrow screen
                // by left-bunching all four tabs on the wide one.
                LanScanTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { onTabSelected(tab) },
                        text = {
                            Text(
                                text = stringResource(tab.labelRes()),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                    )
                }
            }

            when (uiState.selectedTab) {
                LanScanTab.SCAN -> ScanTabContent(
                    uiState = uiState,
                    showCustomField = showCustomField,
                    onRangeModeChanged = onRangeModeChanged,
                    onCustomRangeChanged = onCustomRangeChanged,
                    onManualLatitudeChanged = onManualLatitudeChanged,
                    onManualLongitudeChanged = onManualLongitudeChanged,
                    onCaptureLocation = onCaptureLocation,
                    onClearLocation = onClearLocation,
                    onShowManualEntry = onShowManualEntry,
                    onScanWithCidr = onScanWithCidr,
                    onSmartScan = onSmartScan,
                    onStartScan = onStartScan,
                    onDeviceClick = onDeviceClick,
                    onRecheckLocalNetwork = onRecheckLocalNetwork,
                )
                LanScanTab.HISTORY -> HistoryTabContent(
                    entries = uiState.historyEntries,
                    onRescan = onScanWithCidr,
                    onClearHistory = onClearHistory,
                    onSaveToInventory = onSaveEventToInventory,
                    onCopy = onCopyEvent,
                    onShare = onShareEvent,
                )
                LanScanTab.INVENTORY -> InventoryTabContent(
                    onEditDeviceDetails = { device ->
                        // The full tag/notes editor lives in the Devices tool; jump there with
                        // the device's IP pre-filled rather than maintaining two editors.
                        onNavigateToTool("devices", device.ip)
                    },
                    devices = uiState.knownDevices,
                    searchQuery = uiState.inventorySearchQuery,
                    sortField = uiState.inventorySortField,
                    sortAscending = uiState.inventorySortAscending,
                    onSearchChanged = onInventorySearchChanged,
                    onSortFieldChanged = onInventorySortFieldChanged,
                    onToggleSortOrder = onToggleInventorySortOrder,
                    onToggleKnown = onToggleKnown,
                    onDeleteDevice = onDeleteDevice,
                    onClearInventory = onClearInventory,
                )
                LanScanTab.SAVED -> SavedInventoriesTabContent(
                    inventories = uiState.savedInventories,
                    onCopy = onCopySavedInventory,
                    onShare = onShareSavedInventory,
                    onDelete = onDeleteSavedInventory,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScanTabContent(
    uiState: LanScanUiState,
    showCustomField: Boolean,
    onRangeModeChanged: (ScanRangeMode) -> Unit,
    onCustomRangeChanged: (String) -> Unit,
    onManualLatitudeChanged: (String) -> Unit,
    onManualLongitudeChanged: (String) -> Unit,
    onCaptureLocation: () -> Unit,
    onClearLocation: () -> Unit,
    onShowManualEntry: () -> Unit,
    onScanWithCidr: (String) -> Unit,
    onStartScan: () -> Unit,
    onDeviceClick: (LanDevice) -> Unit,
    onSmartScan: (String) -> Unit = {},
    onRecheckLocalNetwork: () -> Unit = {},
) {
    // First, so that neither the options nor earlier results can push it off the screen.
    if (uiState.localNetworkBlocked) {
        LocalNetworkBlockedNotice(
            onRecheck = onRecheckLocalNetwork,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    if (uiState.smartScanRangeChanged) {
        Text(
            stringResource(R.string.lanscan_smart_changed),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (!uiState.isScanning && (!showCustomField || uiState.customRange.isBlank())) {
        uiState.smartScanRange?.let { cidr ->
            key(cidr) {
                SmartScanAction(cidr, onSmartScan)
            }
        }
    }
    if (uiState.suggestedNetworks.isNotEmpty() || !uiState.isScanning) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = stringResource(R.string.lanscan_suggested_networks),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                uiState.suggestedNetworks.forEach { network ->
                    AssistChip(
                        onClick = { onScanWithCidr(network.cidr) },
                        label = { Text("${network.label} ${network.cidr}") },
                        enabled = !uiState.isScanning,
                    )
                }
                AssistChip(
                    onClick = { onRangeModeChanged(ScanRangeMode.CUSTOM) },
                    label = { Text(stringResource(R.string.lanscan_custom_chip)) },
                    enabled = !uiState.isScanning,
                )
            }
        }
    }

    AnimatedVisibility(visible = showCustomField) {
        OutlinedTextField(
            value = uiState.customRange,
            onValueChange = onCustomRangeChanged,
            label = { Text(stringResource(R.string.lanscan_label_custom_range)) },
            placeholder = { Text(stringResource(R.string.lanscan_placeholder_cidr)) },
            isError = uiState.rangeError != null,
            supportingText = uiState.rangeError?.let { error ->
                { Text(error) }
            },
            singleLine = true,
            enabled = !uiState.isScanning,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
    }

    ScanLocationSection(
        uiState = uiState,
        onCaptureLocation = onCaptureLocation,
        onClearLocation = onClearLocation,
        onShowManualEntry = onShowManualEntry,
        onManualLatitudeChanged = onManualLatitudeChanged,
        onManualLongitudeChanged = onManualLongitudeChanged,
    )

    AnimatedVisibility(visible = uiState.isScanning) {
        LinearProgressIndicator(
            progress = { uiState.progress },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (uiState.subnetInfo.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.lanscan_subnet_label, uiState.subnetInfo),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SuggestionChip(
                onClick = {},
                label = {
                    Text(
                        text = if (uiState.isScanning) {
                            stringResource(R.string.lanscan_found_devices_scanning, uiState.deviceCount)
                        } else {
                            stringResource(R.string.lanscan_device_count, uiState.devices.size)
                        },
                    )
                },
            )
        }
    }

    uiState.error?.let { error ->
        Text(
            text = error,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }

    // Deliberately not styled as an error: an unreachable LAN is a first-class outcome, in the
    // same way as LocationStatus.UNAVAILABLE. The scan did not fail, it simply had no route.
    // The ViewModel only sets this once a scan has finished, but guard on isScanning anyway so a
    // stale reason can never surface mid-scan.
    val emptyScanReason = uiState.emptyScanReason
    if (emptyScanReason != null &&
        !uiState.localNetworkBlocked &&
        uiState.devices.isEmpty() &&
        !uiState.isScanning &&
        uiState.error == null
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(
                        when (emptyScanReason) {
                            EmptyScanReason.NETWORK_UNREACHABLE -> R.string.lanscan_empty_scan_unreachable
                            EmptyScanReason.VPN_ANSWERING -> R.string.lanscan_scan_blocked_vpn
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(
            items = uiState.devices,
            key = { it.ip },
        ) { device ->
            DeviceCard(device = device, onClick = { onDeviceClick(device) })
        }
    }
}

@Composable
private fun SmartScanAction(cidr: String, onStart: (String) -> Unit) {
    val action = stringResource(R.string.lanscan_smart_scan, cidr)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        OutlinedButton(
            onClick = { onStart(cidr) },
            modifier = Modifier.fillMaxWidth().swipeToFillSuggestion(
                suggestion = cidr,
                enabled = true,
                actionLabel = action,
                onFill = onStart,
            ),
        ) { Text(action) }
        Text(
            stringResource(R.string.lanscan_smart_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HistoryTabContent(
    entries: List<LanScanHistoryUiModel>,
    onRescan: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSaveToInventory: (LanScanHistoryUiModel) -> Unit,
    onCopy: (LanScanHistoryUiModel) -> Unit,
    onShare: ((LanScanHistoryUiModel) -> Unit)?,
) {
    if (entries.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.lanscan_history_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(
                items = entries,
                key = { it.id },
            ) { entry ->
                val subnet = entry.subnet
                HistoryCard(
                    entry = entry,
                    onClick = if (subnet != null) {
                        { onRescan(subnet) }
                    } else null,
                    onSaveToInventory = { onSaveToInventory(entry) },
                    onCopy = { onCopy(entry) },
                    onShare = onShare?.let { share -> { share(entry) } },
                )
            }
            item {
                TextButton(
                    onClick = onClearHistory,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.lanscan_history_clear))
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    entry: LanScanHistoryUiModel,
    onClick: (() -> Unit)?,
    onSaveToInventory: () -> Unit,
    onCopy: () -> Unit,
    onShare: (() -> Unit)?,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.subnet ?: "Unknown",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.lanscan_history_devices, entry.deviceCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = relativeTimeText(entry.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.lanscan_cd_copy_event))
            }
            IconButton(onClick = onSaveToInventory) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = stringResource(R.string.lanscan_cd_save_inventory))
            }
            if (onShare != null) IconButton(onClick = onShare) {
                Icon(Icons.Default.Share, contentDescription = stringResource(R.string.lanscan_cd_share_event))
            }
        }
    }
}

@Composable
internal fun SavedInventoriesTabContent(
    inventories: List<com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry>,
    onCopy: (com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry) -> Unit,
    onShare: ((com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry) -> Unit)?,
    onDelete: (Long) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry?>(null) }
    var compareFrom by rememberSaveable { mutableStateOf<Long?>(null) }
    var compareTo by rememberSaveable { mutableStateOf<Long?>(null) }
    val summary = rememberSavedSummary(inventories)
    val first = inventories.firstOrNull { it.id == compareFrom }
    val second = inventories.firstOrNull { it.id == compareTo }
    if (first != null && second != null) {
        SavedScanComparisonDialog(first, second) {
            compareFrom = null
            compareTo = null
        }
    }
    pendingDelete?.let { inventory ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.lanscan_saved_delete_title)) },
            text = { Text(stringResource(R.string.lanscan_saved_delete_message, inventory.name)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(inventory.id)
                    pendingDelete = null
                }) { Text(stringResource(R.string.lanscan_saved_delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.lanscan_inventory_clear_cancel)) }
            },
        )
    }
    if (inventories.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.lanscan_saved_empty), textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (first != null) {
            item(key = "compare_selection") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            R.string.lanscan_compare_pick,
                            stringResource(
                                R.string.lanscan_compare_snapshot,
                                DisplayText.flatten(first.name).orEmpty(),
                                savedScanCaptureTime(first.capturedAt),
                            ),
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        compareFrom = null
                        compareTo = null
                    }) {
                        Text(stringResource(R.string.lanscan_inventory_clear_cancel))
                    }
                }
            }
        }
        items(inventories, key = { it.id }) { inventory ->
            // Keep the list anchored to its first row while decoding finishes. Inserting a
            // new keyed row above it would put the summary off screen on first display.
            if (inventory.id == inventories.first().id && first == null && summary != null) {
                SavedScanSummaryCard(summary) {
                    compareFrom = summary.earlierId
                    compareTo = summary.laterId
                }
                Spacer(Modifier.height(8.dp))
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            DisplayText.flatten(inventory.name).orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(savedScanCaptureTime(inventory.capturedAt), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.lanscan_history_devices, inventory.deviceCount), style = MaterialTheme.typography.bodySmall)
                        inventory.subnet?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    IconButton(onClick = { onCopy(inventory) }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.lanscan_cd_copy_inventory))
                    }
                    if (onShare != null) IconButton(onClick = { onShare(inventory) }) {
                        Icon(Icons.Default.Share, contentDescription = stringResource(R.string.lanscan_cd_share_inventory))
                    }
                    IconButton(onClick = { pendingDelete = inventory }) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.lanscan_cd_delete_inventory))
                    }
                }
                if (inventories.size > 1 && first?.id != inventory.id) {
                    TextButton(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        onClick = {
                            if (first == null) {
                                compareFrom = inventory.id
                                compareTo = null
                            } else {
                                compareTo = inventory.id
                            }
                        },
                    ) {
                        Text(stringResource(if (first == null) R.string.lanscan_compare else R.string.lanscan_compare_with))
                    }
                }
            }
        }
    }
}

/**
 * Location tagging for a scan.
 *
 * One tap replaces two decimal text fields. The app already had the capability — it requested
 * `ACCESS_FINE_LOCATION` on entry and silently preferred a device fix over anything typed — but
 * showed only the manual fields, so the user was invited to type coordinates for something
 * already being captured, with no feedback either way.
 *
 * Manual entry survives as the fallback for [LocationStatus.UNAVAILABLE], which is a real and
 * common outcome (indoors, after a reboot, permission denied, location services off).
 *
 * Stateless by design: `LanScanContent` is the composition-smoke-test seam, so everything here
 * arrives as parameters rather than being read from a ViewModel.
 */
@Composable
internal fun ScanLocationSection(
    uiState: LanScanUiState,
    onCaptureLocation: () -> Unit,
    onClearLocation: () -> Unit,
    onShowManualEntry: () -> Unit,
    onManualLatitudeChanged: (String) -> Unit,
    onManualLongitudeChanged: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        when (uiState.locationStatus) {
            LocationStatus.FOUND -> {
                val fix = uiState.capturedLocation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (fix == null) {
                            ""
                        } else {
                            stringResource(
                                R.string.lanscan_location_captured,
                                formatCoordinate(fix.latitude),
                                formatCoordinate(fix.longitude),
                            )
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearLocation) {
                        Text(stringResource(R.string.lanscan_location_clear))
                    }
                }
            }

            LocationStatus.UNAVAILABLE -> {
                Text(
                    text = stringResource(R.string.lanscan_location_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!uiState.showManualLocationEntry) {
                    TextButton(onClick = onShowManualEntry) {
                        Text(stringResource(R.string.lanscan_location_enter_manually))
                    }
                }
            }

            LocationStatus.IDLE, LocationStatus.CAPTURING -> {
                OutlinedButton(
                    onClick = onCaptureLocation,
                    enabled = uiState.locationStatus != LocationStatus.CAPTURING,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (uiState.locationStatus == LocationStatus.CAPTURING) {
                                R.string.lanscan_location_capturing
                            } else {
                                R.string.lanscan_location_use_my_location
                            },
                        ),
                    )
                }
            }
        }

        if (uiState.showManualLocationEntry) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = uiState.manualLatitude,
                    onValueChange = onManualLatitudeChanged,
                    label = { Text(stringResource(R.string.lanscan_label_latitude)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = uiState.manualLongitude,
                    onValueChange = onManualLongitudeChanged,
                    label = { Text(stringResource(R.string.lanscan_label_longitude)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        }
    }
}

/** Five decimals is ~1 m — more precision than a last-known fix has, and less noise on screen. */
private fun formatCoordinate(value: Double): String = String.format(java.util.Locale.US, "%.5f", value)

/**
 * Tab label lookup. Kept here rather than on the enum because [LanScanTab] lives in `model/`,
 * which is otherwise free of Android resource references.
 */
@StringRes
private fun LanScanTab.labelRes(): Int = when (this) {
    LanScanTab.SCAN -> R.string.lanscan_tab_scan
    LanScanTab.HISTORY -> R.string.lanscan_tab_history
    LanScanTab.INVENTORY -> R.string.lanscan_tab_inventory
    LanScanTab.SAVED -> R.string.lanscan_tab_saved
}

@Composable
internal fun relativeTimeText(timestampMs: Long): String {
    val now = remember(timestampMs) { System.currentTimeMillis() }
    val diff = now - timestampMs
    return when {
        diff < 60_000 -> stringResource(R.string.lanscan_time_just_now)
        diff < 3_600_000 -> stringResource(R.string.lanscan_time_minutes_ago, (diff / 60_000).toInt())
        diff < 86_400_000 -> stringResource(R.string.lanscan_time_hours_ago, (diff / 3_600_000).toInt())
        else -> stringResource(R.string.lanscan_time_days_ago, (diff / 86_400_000).toInt())
    }
}

@Composable
private fun DeviceCard(device: LanDevice, onClick: () -> Unit) {
    val discoveryText = when (device.discoveryMethod) {
        DiscoveryMethod.PING -> stringResource(R.string.lanscan_discovery_ping)
        DiscoveryMethod.MDNS -> stringResource(R.string.lanscan_discovery_mdns)
        DiscoveryMethod.SSDP -> stringResource(R.string.lanscan_discovery_ssdp)
        DiscoveryMethod.NETBIOS -> stringResource(R.string.lanscan_discovery_netbios)
        DiscoveryMethod.MULTIPLE -> stringResource(R.string.lanscan_discovery_both)
    }
    val secondaryLine = buildString {
        DisplayText.flatten(device.osGuess)?.let { append(it) }
        if (isNotEmpty()) append(" · ")
        append(discoveryText)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (device.isReachable) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.ip,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                DisplayText.flatten(device.hostname)?.let { hostname ->
                    Text(
                        text = hostname,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                device.macAddress?.let { mac ->
                    Text(
                        text = stringResource(R.string.lanscan_mac_label, mac),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                }

                Text(
                    text = secondaryLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                DisplayText.flatten(device.deviceType)?.let { type ->
                    Text(
                        text = type,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                    )
                }

                val serviceNames = deviceCardServiceNames(device.services)
                serviceNames.take(3).forEach { displayName ->
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                if (serviceNames.size > 3) {
                    Text(
                        text = "+${serviceNames.size - 3}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DeviceCardPreview() {
    MaterialTheme {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DeviceCard(
                device = LanDevice(
                    ip = "192.168.1.42",
                    hostname = "onn.-Streaming-Device-10e164d58de7c09256650a369c4f9acf",
                    isReachable = true,
                    deviceType = "Chromecast",
                    osGuess = "Android",
                    discoveryMethod = DiscoveryMethod.MULTIPLE,
                    services = listOf(
                        "_googlecast._tcp.",
                        "_spotify-connect._tcp.",
                        "_airplay._tcp.",
                        "_raop._tcp.",
                    ),
                ),
                onClick = {},
            )
            DeviceCard(
                device = LanDevice(
                    ip = "192.168.1.1",
                    isReachable = true,
                    discoveryMethod = DiscoveryMethod.PING,
                ),
                onClick = {},
            )
        }
    }
}
