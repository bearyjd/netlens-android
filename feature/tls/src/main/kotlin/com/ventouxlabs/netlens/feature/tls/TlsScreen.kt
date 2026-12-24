package com.ventouxlabs.netlens.feature.tls

import com.ventouxlabs.netlens.feature.tls.engine.isValidTlsHost
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material3.Button
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.HostSuggestionChips
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.OnNewLinkedValue
import com.ventouxlabs.netlens.core.ui.orderHostSuggestions
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.swipeToFillSuggestion
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.feature.tls.model.TlsCertInfo
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult
import com.ventouxlabs.netlens.feature.tls.model.TlsUiState

/** WHOIS refuses the trailing dot of a fully qualified name, which TLS Inspector accepts. */
internal fun whoisTarget(host: String): String = host.trim().removeSuffix(".")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TlsScreen(
    takeRun: (String) -> String? = { null },
    onBack: () -> Unit = {},
    initialHost: String? = null,
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    viewModel: TlsViewModel = hiltViewModel(),
    savedTargetsViewModel: SavedTlsTargetsViewModel = hiltViewModel(),
    suggestionsViewModel: TlsSuggestionsViewModel = hiltViewModel(),
) {
    val suggestionSources by suggestionsViewModel.sources.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()
    var host by rememberSaveable { mutableStateOf(initialHost ?: "") }
    var portText by rememberSaveable { mutableStateOf("443") }
    LaunchedEffect(initialHost) {
        if (initialHost != null) {
            val port = takeRun(initialHost)?.toIntOrNull()
            if (port != null && viewModel.runTarget(initialHost, port)) portText = port.toString()
        }
    }
    OnNewLinkedValue(initialHost) { linked ->
        host = linked
        portText = "443"
        viewModel.reset()
    }
    val saved by savedTargetsViewModel.state.collectAsStateWithLifecycle()
    var showSaved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showSaved) {
        if (showSaved) savedTargetsViewModel.refresh()
    }
    if (showSaved) {
        SavedTlsTargetsDialog(
            state = saved,
            canOpen = uiState !is TlsUiState.Loading,
            onRun = { id ->
                val target = savedTargetsViewModel.targetToOpen(id)
                if (target != null && viewModel.runTarget(target.host, target.port)) {
                    host = target.host
                    portText = target.port.toString()
                    showSaved = false
                }
            },
            onOpen = { id ->
                openSavedTlsTarget(id, savedTargetsViewModel, viewModel)?.let { form ->
                    host = form.host
                    portText = form.portText
                    showSaved = false
                }
            },
            onRemove = savedTargetsViewModel::remove,
            onRetry = savedTargetsViewModel::refresh,
            onDismiss = { showSaved = false },
        )
    }
    if (saved.draft != null) {
        SaveTlsTargetDialog(
            state = saved,
            onSave = savedTargetsViewModel::save,
            onDismiss = savedTargetsViewModel::dismissSave,
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tls_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                actions = {
                    (uiState as? TlsUiState.Success)?.result?.let { result ->
                        IconButton(
                            onClick = {
                                savedTargetsViewModel.beginSave(result.toTargetOptions())
                            },
                        ) {
                            Icon(Icons.Default.BookmarkAdd, stringResource(R.string.tls_save_target))
                        }
                    }
                    IconButton(onClick = { showSaved = true }) {
                        Icon(Icons.Default.Bookmark, stringResource(R.string.tls_saved_targets))
                    }
                    ResultActions(
                        hasResults = uiState is TlsUiState.Success,
                        isPro = isPro,
                        onCopy = { ResultExporter.copyToClipboard(context, "TLS Inspector", viewModel.buildExportText()) },
                        copyContentDescription = stringResource(R.string.tls_cd_copy_results),
                        onShare = { ResultExporter.shareAsText(context, "TLS Inspector Results", viewModel.buildExportText()) },
                        shareContentDescription = stringResource(R.string.tls_cd_share),
                    )
                },
            )
        },
    ) { innerPadding ->
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        TlsInputForm(
            host = host,
            portText = portText,
            isRunning = uiState is TlsUiState.Loading,
            suggestions = suggestionSources,
            onHostChange = { host = it },
            onPortChange = { portText = it },
            onInspect = {
                host = HostName.removeTypingSpaces(host)
                viewModel.inspect(host, inspectionPort(portText))
            },
        )

        Spacer(modifier = Modifier.height(16.dp))

        when (val state = uiState) {
            is TlsUiState.Idle -> { /* empty */ }

            is TlsUiState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            is TlsUiState.LocalNetworkBlocked -> {
                LocalNetworkBlockedNotice(onRecheck = viewModel::refreshLocalNetworkAccess)
            }

            is TlsUiState.Error -> {
                Text(
                    text = state.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            is TlsUiState.Success -> {
                ResultContent(result = state.result)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AssistChip(
                        onClick = { onNavigateToTool("whois", whoisTarget(host)) },
                        label = { Text(stringResource(R.string.tls_action_whois)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("httptester", "https://${host.trim()}") },
                        label = { Text(stringResource(R.string.tls_action_http_test)) },
                    )
                }
            }
        }
    }
    }
}

/** The host and port fields, the host chips and the Inspect button. */
@Composable
internal fun TlsInputForm(
    host: String,
    portText: String,
    isRunning: Boolean,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onInspect: () -> Unit,
    modifier: Modifier = Modifier,
    suggestions: HostSuggestionSources = HostSuggestionSources(),
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = host,
            onValueChange = onHostChange,
            label = { Text(stringResource(R.string.tls_label_hostname)) },
            placeholder = { Text(stringResource(R.string.tls_hint_hostname)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier
                .fillMaxWidth()
                .swipeToFillSuggestion(
                    suggestion = stringResource(R.string.tls_suggestion_hostname),
                    enabled = host.isEmpty(),
                    actionLabel = stringResource(
                        R.string.tls_action_use_example,
                        stringResource(R.string.tls_suggestion_hostname),
                    ),
                    onFill = onHostChange,
                ),
        )

        // Fills the host, and the port when the chip carries one; never starts an inspection.
        val chips = remember(suggestions, host) { orderHostSuggestions(suggestions, host) }
        Spacer(modifier = Modifier.height(8.dp))
        // Disabled, not removed, during an inspection: removing the row would move the controls under it.
        HostSuggestionChips(
            suggestions = chips,
            onPaste = { raw ->
                val host = HostName.fromClipboard(raw)?.takeIf(::isValidTlsHost)
                if (host != null) onHostChange(host)
                host != null
            },
            onPick = { picked ->
                onHostChange(picked.host)
                picked.port?.let { onPortChange(it.toString()) }
            },
            enabled = !isRunning,
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = portText,
            onValueChange = { onPortChange(it.filter { c -> c.isDigit() }) },
            label = { Text(stringResource(R.string.tls_label_port)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onInspect,
            enabled = host.isNotBlank() && !isRunning,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.tls_button_inspect))
        }
    }
}

@Composable
private fun ResultContent(result: TlsInspectResult) {
    if (!result.namesHost) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
            ),
        ) {
            Text(
                text = stringResource(R.string.tls_name_mismatch, result.host),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            InfoRow(label = "Protocol", value = result.protocol)
            HorizontalDivider()
            InfoRow(label = "Cipher Suite", value = result.cipherSuite)
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Text(
        text = "Certificate Chain (${result.certificates.size})",
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 8.dp),
    )

    result.certificates.forEachIndexed { index, cert ->
        CertificateCard(
            cert = cert,
            index = index,
        )
        if (index < result.certificates.lastIndex) {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun CertificateCard(
    cert: TlsCertInfo,
    index: Int,
) {
    var expanded by rememberSaveable { mutableStateOf(index == 0) }
    val expiryColor = when {
        cert.isExpired -> MaterialTheme.colorScheme.error
        cert.daysUntilExpiry < 30 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cert.subjectCN,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = when {
                            cert.isExpired -> "Expired"
                            cert.daysUntilExpiry < 30 -> "${cert.daysUntilExpiry}d until expiry"
                            else -> "${cert.daysUntilExpiry}d remaining"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = expiryColor,
                    )
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider()
                    InfoRow(label = "Subject", value = cert.subjectCN)
                    InfoRow(label = "Issuer", value = cert.issuerCN)
                    InfoRow(label = "Serial", value = cert.serialNumber)
                    InfoRow(label = "Valid From", value = cert.notBefore)
                    InfoRow(label = "Valid Until", value = cert.notAfter)
                    InfoRow(label = "Algorithm", value = cert.signatureAlgorithm)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
