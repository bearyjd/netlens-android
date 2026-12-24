package com.ventouxlabs.netlens.feature.devices

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.material3.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.data.model.DeviceTags
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.PermissionStatus
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.StampChip
import com.ventouxlabs.netlens.core.data.preferences.WatchRunRecord
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import com.ventouxlabs.netlens.core.ui.rememberPermissionGate
import com.ventouxlabs.netlens.core.data.model.UserDetails
import com.ventouxlabs.netlens.feature.devices.model.DeviceDetailsEdit
import com.ventouxlabs.netlens.feature.devices.model.DevicesUiState
import com.ventouxlabs.netlens.feature.devices.model.WatchCadence
import com.ventouxlabs.netlens.feature.devices.model.label
import com.ventouxlabs.netlens.feature.devices.model.shownReason
import com.ventouxlabs.netlens.feature.devices.model.displayName

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    onBack: () -> Unit = {},
    /** Pre-fills the search box — how "Tag this host" from a LAN scan lands on one device. */
    initialQuery: String? = null,
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    viewModel: DevicesViewModel = hiltViewModel(),
) {
    // Applied once, not on every recomposition: the key is a constant nav argument, so without
    // the flag a rotation re-imposes the incoming filter over whatever the user has since typed
    // (or cleared) — the ViewModel outlives the composition, the effect does not.
    var queryApplied by rememberSaveable(initialQuery) { mutableStateOf(false) }
    LaunchedEffect(initialQuery) {
        if (initialQuery != null && !queryApplied) {
            viewModel.setSearchQuery(initialQuery)
            queryApplied = true
        }
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var requestedWatch by rememberSaveable { mutableStateOf(false) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    val notificationGate = rememberPermissionGate(Manifest.permission.POST_NOTIFICATIONS)
    LaunchedEffect(uiState.masterWatchEnabled, requestedWatch, uiState.watchError) {
        if (requestedWatch && uiState.watchError != null) requestedWatch = false
        if (requestedWatch && uiState.masterWatchEnabled) {
            requestedWatch = false
            showRationale = isPro && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                notificationGate.status == PermissionStatus.REQUESTABLE
        }
    }
    if (showRationale && isPro && uiState.masterWatchEnabled) {
        WatchNotificationRationale(
            onContinue = {
                showRationale = false
                notificationGate.request()
            },
            onDismiss = { showRationale = false },
        )
    }
    var alertsOpen by rememberSaveable { mutableStateOf(false) }

    if (alertsOpen) {
        val alerts by viewModel.alerts.collectAsStateWithLifecycle(initialValue = null)
        DeviceAlertHistorySheet(
            alerts = alerts,
            onDismiss = { alertsOpen = false },
            onOpenDevice = { alertId ->
                alertsOpen = false
                viewModel.selectAlertDevice(alertId)
            },
        )
    }

    uiState.watchError?.let { messageRes ->
        val message = stringResource(messageRes)
        LaunchedEffect(messageRes) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearWatchError()
        }
    }

    DevicesContent(
        state = uiState,
        isPro = isPro,
        onBack = onBack,
        onCopyResults = { ResultExporter.copyToClipboard(context, "Devices", viewModel.buildExportText()) },
        onShareResults = { ResultExporter.shareAsText(context, "Device Inventory", viewModel.buildExportText()) },
        watchSection = {
            WatchSection(
                isPro = isPro,
                watchedNetworks = uiState.watchedNetworks,
                cadence = uiState.cadence,
                masterEnabled = uiState.masterWatchEnabled,
                showSkippedByVpn = uiState.showWatchSkippedByVpn,
                showLocalNetworkBlocked = uiState.showLocalNetworkBlocked,
                onRecheckLocalNetwork = viewModel::refreshLocalNetworkAccess,
                showStatus = uiState.showWatchStatus,
                watchRun = uiState.watchRun,
                onRewatch = viewModel::rewatch,
                onWatchThisNetwork = viewModel::watchCurrentNetwork,
                onToggleNetwork = viewModel::toggleNetworkWatch,
                onRemoveNetwork = viewModel::removeWatchedNetwork,
                onMasterToggle = { enabled ->
                    requestedWatch = enabled
                    viewModel.toggleWatch(enabled, isPro)
                },
                onCadenceChange = { cadence -> viewModel.setCadence(cadence, isPro) },
            )
        },
        onAutoMergeToggle = viewModel::setAutoMergeDevices,
        onOpenSuggestions = viewModel::openSuggestions,
        onCloseSuggestions = viewModel::closeSuggestions,
        onMergeSuggestion = viewModel::acceptSuggestion,
        onRejectSuggestion = viewModel::rejectSuggestion,
        onSearchQueryChanged = viewModel::setSearchQuery,
        onToggleTag = viewModel::toggleTagFilter,
        onClearTags = viewModel::clearTagFilters,
        onSelectDevice = viewModel::selectDevice,
        onSaveDetails = viewModel::saveDetails,
        onToggleKnown = viewModel::toggleKnown,
        onDelete = viewModel::delete,
        onNavigateToTool = { route, query ->
            viewModel.dropUndoneDraft()
            onNavigateToTool(route, query)
        },
        onConfirmWatch = {
            if (isPro) {
                viewModel.confirmWatch()
            } else {
                requestedWatch = false
                viewModel.cancelWatch()
            }
        },
        onCancelWatch = {
            requestedWatch = false
            viewModel.cancelWatch()
        },
        snackbarHostState = snackbarHostState,
        alertHistoryAction = {
            IconButton(onClick = { alertsOpen = true }) {
                Icon(Icons.Default.Notifications, stringResource(R.string.devices_alert_history))
            }
        },
    )
}

/** State-driven screen body, kept separate from Hilt wiring for composition smoke tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicesContent(
    state: DevicesUiState,
    isPro: Boolean,
    onBack: () -> Unit,
    onCopyResults: () -> Unit,
    onShareResults: () -> Unit,
    watchSection: @Composable () -> Unit,
    onAutoMergeToggle: (Boolean) -> Unit,
    onOpenSuggestions: () -> Unit,
    onCloseSuggestions: () -> Unit,
    onMergeSuggestion: (key: String, isKnown: Boolean?, confirmed: Boolean) -> Unit,
    onRejectSuggestion: (key: String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onClearTags: () -> Unit,
    onSelectDevice: (Long?) -> Unit,
    onSaveDetails: (Long, UserDetails, DeviceDetailsEdit) -> Unit,
    onToggleKnown: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNavigateToTool: (String, String) -> Unit,
    onConfirmWatch: () -> Unit = {},
    onCancelWatch: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    alertHistoryAction: @Composable () -> Unit = {},
) {
    state.watchConfirm?.let { WatchConfirmDialog(it, onConfirm = onConfirmWatch, onCancel = onCancelWatch) }
    // From the unfiltered inventory, or the vanished row's last copy: see DevicesUiState.selectedDevice.
    val selected = state.selectedDevice?.takeIf { it.id == state.selectedDeviceId }
    if (selected != null) {
        DeviceDetailSheet(
            device = selected,
            onDismiss = { onSelectDevice(null) },
            onSaveDetails = { base, edit -> onSaveDetails(selected.id, base, edit) },
            onToggleKnown = { onToggleKnown(selected.id) },
            onDelete = { onDelete(selected.id) },
            onNavigateToTool = onNavigateToTool,
            knownTags = state.availableTags,
            draft = state.detailDraft,
            saving = state.detailSaving,
            notice = state.detailNotice,
        )
    }

    if (state.suggestionsOpen) {
        MergeSuggestionsSheet(
            suggestions = state.suggestions,
            busyKey = state.suggestionBusyKey,
            message = state.suggestionMessage,
            onDismiss = onCloseSuggestions,
            onMerge = onMergeSuggestion,
            onNotTheSame = onRejectSuggestion,
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.devices_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.navigate_back))
                    }
                },
                actions = {
                    alertHistoryAction()
                    ResultActions(
                        // Always true: the inventory is persistent, so unlike a scan tool there is
                        // no "no results yet" state that should hide the copy button.
                        hasResults = true,
                        isPro = isPro,
                        onCopy = onCopyResults,
                        copyContentDescription = stringResource(R.string.devices_cd_copy_results),
                        onShare = onShareResults,
                        shareContentDescription = stringResource(R.string.devices_cd_share),
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            watchSection()
            state.autoMergeEnabled?.let { AutoMergeRow(enabled = it, onToggle = onAutoMergeToggle) }
            if (state.suggestions.isNotEmpty()) {
                MergeSuggestionsBanner(count = state.suggestions.size, onClick = onOpenSuggestions)
            }
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChanged,
                placeholder = { Text(stringResource(R.string.devices_search_placeholder)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChanged("") }) {
                            Icon(Icons.Default.Close, stringResource(R.string.devices_clear_search))
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )

            TagFilterRow(
                availableTags = state.availableTags,
                activeTags = state.activeTags,
                onToggleTag = onToggleTag,
                onClearTags = onClearTags,
            )

            // Partition once per device-list change rather than on every recomposition
            // (every search keystroke, selection, and isPro emission re-filtered twice).
            val (newDevices, knownDevices) = remember(state.devices) {
                state.devices.partition { !it.isKnown }
            }

            if (state.devices.isEmpty()) {
                Text(
                    if (state.searchQuery.isBlank()) stringResource(R.string.devices_empty)
                    else stringResource(R.string.devices_no_results),
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    // Keys are namespaced per section even though `partition` guarantees the two
                    // lists are disjoint. That guarantee lives at line 179, not here, and it is
                    // the kind that quietly disappears — build these from two Room queries
                    // instead of one partition and every device in both lists collides. #116 was
                    // exactly this: two items() in one LazyColumn keyed on raw ids that were
                    // disjoint right up until they weren't.
                    if (newDevices.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.devices_section_new)) }
                        items(newDevices, key = { "new_${it.id}" }) { DeviceRow(it) { onSelectDevice(it.id) } }
                    }
                    if (knownDevices.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.devices_section_known)) }
                        items(knownDevices, key = { "known_${it.id}" }) { DeviceRow(it) { onSelectDevice(it.id) } }
                    }
                }
            }
        }
    }
}

/** Kill switch for automatic duplicate merging; available to every user, unlike the Pro watch section. Hidden until the preference loads. */
@Composable
private fun AutoMergeRow(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(R.string.devices_auto_merge_title))
            Text(
                stringResource(R.string.devices_auto_merge_summary),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        // The Row owns the toggle semantics, so the Switch itself is not a second focus target.
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    )
    HorizontalDivider()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagFilterRow(
    availableTags: List<String>,
    activeTags: Set<String>,
    onToggleTag: (String) -> Unit,
    onClearTags: () -> Unit,
) {
    if (availableTags.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.devices_filter_by_tag),
                style = MaterialTheme.typography.labelMedium,
            )
            if (activeTags.isNotEmpty()) {
                TextButton(onClick = onClearTags) {
                    Text(stringResource(R.string.devices_filter_clear))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            availableTags.forEach { tag ->
                FilterChip(
                    selected = activeTags.any { it.equals(tag, ignoreCase = true) },
                    onClick = { onToggleTag(tag) },
                    label = { Text(tag) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DeviceRow(device: KnownDeviceEntity, onClick: () -> Unit) {
    val tags = remember(device.tags) { DeviceTags.parse(device.tags) }
    ListItem(
        headlineContent = { Text(device.displayName()) },
        supportingContent = {
            Column {
                Text(
                    "${device.ip}  ·  ${device.macAddress ?: stringResource(R.string.devices_mac_unknown)}",
                    style = MaterialTheme.typography.labelSmall,
                )
                device.location?.let { location ->
                    Text(
                        stringResource(R.string.devices_row_location, location),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        tags.forEach { tag ->
                            StampChip(text = tag)
                        }
                    }
                }
            }
        },
        modifier = Modifier.clickable(onClick = onClick).fillMaxWidth().padding(horizontal = 4.dp),
    )
    HorizontalDivider()
}

@Composable
internal fun WatchNotificationRationale(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.devices_watch_alert_title)) },
        text = { Text(stringResource(R.string.devices_watch_alert_reason)) },
        confirmButton = {
            TextButton(onClick = onContinue) { Text(stringResource(R.string.devices_watch_continue)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.devices_watch_not_now)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchSection(
    isPro: Boolean,
    watchedNetworks: List<WatchedNetworkEntity>,
    cadence: WatchCadence,
    masterEnabled: Boolean,
    showSkippedByVpn: Boolean,
    showLocalNetworkBlocked: Boolean,
    onRecheckLocalNetwork: () -> Unit,
    showStatus: Boolean,
    watchRun: WatchRunRecord,
    onRewatch: (WatchedNetworkEntity) -> Unit,
    onWatchThisNetwork: () -> Unit,
    onToggleNetwork: (Long, Boolean) -> Unit,
    onRemoveNetwork: (Long) -> Unit,
    onMasterToggle: (Boolean) -> Unit,
    onCadenceChange: (WatchCadence) -> Unit,
) {
    val context = LocalContext.current
    var notificationsEnabled by remember(masterEnabled) {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val proStatus = LocalProStatus.current
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.devices_watch_section), style = MaterialTheme.typography.titleMedium)
        if (!isPro) {
            val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<Activity>().firstOrNull()
            TextButton(onClick = { activity?.let(proStatus::launchPurchase) }, enabled = activity != null) {
                Text(stringResource(R.string.devices_watch_pro_upsell))
            }
            return@Column
        }
        if (masterEnabled && !notificationsEnabled) {
            AssistChip(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(intent)
                    } catch (e: ActivityNotFoundException) {
                        // AOSP forks without a notification settings activity (rare).
                        Log.w("DevicesScreen", "ACTION_APP_NOTIFICATION_SETTINGS not handled", e)
                        context.startActivity(
                            Intent(Settings.ACTION_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                label = { Text(stringResource(R.string.devices_watch_notif_prompt)) },
                leadingIcon = { Icon(Icons.Default.NotificationsOff, null) },
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.devices_watch_master))
            Switch(
                checked = masterEnabled,
                onCheckedChange = onMasterToggle,
            )
        }
        if (showStatus) {
            WatchStatusLine(cadence, watchRun)
        }
        if (showLocalNetworkBlocked) {
            LocalNetworkBlockedNotice(onRecheck = onRecheckLocalNetwork)
        }
        if (showSkippedByVpn) {
            WatchSkippedByVpnNotice()
        }
        TextButton(onClick = { advanced = !advanced }) {
            Text(stringResource(if (advanced) R.string.devices_watch_hide_advanced else R.string.devices_watch_advanced))
        }
        if (advanced) {
            Text(stringResource(R.string.devices_watch_cadence), style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WatchCadence.entries.forEach { option ->
                    FilterChip(
                        selected = option == cadence,
                        onClick = { onCadenceChange(option) },
                        label = { Text(cadenceLabel(option)) },
                    )
                }
            }
        }
        if (masterEnabled) {
            OutlinedButton(onClick = onWatchThisNetwork, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.devices_watch_this_network))
            }
        }
        watchedNetworks.forEach { network ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(network.label(), style = MaterialTheme.typography.labelSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = network.watchEnabled,
                        onCheckedChange = { onToggleNetwork(network.id, it) },
                    )
                    TextButton(onClick = { onRemoveNetwork(network.id) }) {
                        Text(stringResource(R.string.devices_watch_remove))
                    }
                }
            }
            if (showStatus && watchRun.lastResult == WatchRunResult.COULD_NOT_VERIFY && network.watchEnabled &&
                NetworkKey.parse(network.identityKey)?.kind == NetworkKey.Kind.GATEWAY_MAC
            ) {
                TextButton(onClick = { onRewatch(network) }) {
                    Text(stringResource(R.string.devices_rewatch))
                }
            }
        }
    }
    HorizontalDivider()
}

/**
 * One honest line about the background watch: how often it is meant to run, when it last checked,
 * and, if the latest run did not check, why. "Last checked" moves only on a run that recorded
 * devices, so a run that was skipped never makes the network look freshly checked.
 */
@Composable
internal fun WatchStatusLine(
    cadence: WatchCadence,
    run: WatchRunRecord,
    formatTime: (Long) -> String = rememberWatchTimeFormatter(),
) {
    val every = cadencePhrase(cadence)
    val checked = run.lastSweptAt?.let { stringResource(R.string.devices_watch_status_checked, every, formatTime(it)) }
        ?: stringResource(R.string.devices_watch_status_never, every)
    val attempt = run.lastAttemptAt?.let(formatTime).orEmpty()
    val why = when (run.shownReason()) {
        null, WatchRunResult.SWEPT -> null
        WatchRunResult.SKIPPED_BY_VPN -> stringResource(R.string.devices_watch_status_skipped_vpn, attempt)
        WatchRunResult.LOCAL_NETWORK_BLOCKED -> stringResource(R.string.devices_watch_status_local_network, attempt)
        WatchRunResult.COULD_NOT_VERIFY -> stringResource(R.string.devices_watch_status_unverified, attempt)
        WatchRunResult.NOT_ON_WATCHED_NETWORK -> stringResource(R.string.devices_watch_status_away, attempt)
        WatchRunResult.FAILED -> stringResource(R.string.devices_watch_status_failed, attempt)
    }
    Text(
        text = listOfNotNull(checked, why, stringResource(R.string.devices_watch_status_best_effort)).joinToString(" "),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Time of day for today, date and time for anything older. */
@Composable
private fun rememberWatchTimeFormatter(): (Long) -> String {
    val context = LocalContext.current
    return remember(context) {
        { millis ->
            val dateIfNotToday = if (DateUtils.isToday(millis)) 0 else DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL
            DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_TIME or dateIfNotToday)
        }
    }
}

@Composable
private fun cadencePhrase(cadence: WatchCadence): String =
    when (cadence) {
        WatchCadence.FIFTEEN_MIN -> stringResource(R.string.devices_watch_every_15)
        WatchCadence.THIRTY_MIN -> stringResource(R.string.devices_watch_every_30)
        WatchCadence.ONE_HOUR -> stringResource(R.string.devices_watch_every_60)
        WatchCadence.SIX_HOURS -> stringResource(R.string.devices_watch_every_360)
    }

/** Not styled as an error, like the LAN scan's blocked notice: nothing failed, the sweep was held back. */
@Composable
internal fun WatchSkippedByVpnNotice() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = stringResource(R.string.devices_watch_skipped_vpn),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun cadenceLabel(cadence: WatchCadence): String =
    when (cadence) {
        WatchCadence.FIFTEEN_MIN -> stringResource(R.string.devices_watch_cadence_15)
        WatchCadence.THIRTY_MIN -> stringResource(R.string.devices_watch_cadence_30)
        WatchCadence.ONE_HOUR -> stringResource(R.string.devices_watch_cadence_60)
        WatchCadence.SIX_HOURS -> stringResource(R.string.devices_watch_cadence_360)
    }
