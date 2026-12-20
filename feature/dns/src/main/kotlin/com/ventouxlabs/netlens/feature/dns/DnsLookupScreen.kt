package com.ventouxlabs.netlens.feature.dns

import com.ventouxlabs.netlens.feature.dns.engine.isValidDnsName
import com.ventouxlabs.netlens.core.network.HostName
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AssistChip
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import com.ventouxlabs.netlens.core.ui.HostSuggestionChips
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.ResultActions
import com.ventouxlabs.netlens.core.ui.orderHostSuggestions
import com.ventouxlabs.netlens.core.ui.swipeToFillSuggestion
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.feature.dns.model.DnsError
import com.ventouxlabs.netlens.feature.dns.model.DnsLookupUiState
import com.ventouxlabs.netlens.feature.dns.model.DnsRecord
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnsLookupScreen(
    takeRun: (String) -> String? = { null },
    onBack: () -> Unit = {},
    initialDomain: String? = null,
    viewModel: DnsLookupViewModel = hiltViewModel(),
    onNavigateToTool: (String, String) -> Unit = { _, _ -> },
    savedQueriesViewModel: SavedDnsQueriesViewModel = hiltViewModel(),
    suggestionsViewModel: DnsSuggestionsViewModel = hiltViewModel(),
) {
    LaunchedEffect(initialDomain) {
        if (initialDomain != null) {
            viewModel.applyInitialDomain(initialDomain)
            takeRun(initialDomain)?.let { types ->
                viewModel.runQuery(com.ventouxlabs.netlens.core.data.preferences.DnsQueryOptions(initialDomain, types.split(',').toSet()))
            }
        }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saved by savedQueriesViewModel.state.collectAsStateWithLifecycle()
    val suggestionSources by suggestionsViewModel.sources.collectAsStateWithLifecycle()
    var showSaved by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showSaved) {
        if (showSaved) savedQueriesViewModel.refresh()
    }
    if (showSaved) {
        SavedDnsQueriesDialog(
            state = saved,
            canOpen = !state.isLoading,
            onRun = { id ->
                val query = savedQueriesViewModel.targetToOpen(id)
                if (query != null && viewModel.runQuery(query)) showSaved = false
            },
            onOpen = { id ->
                val query = savedQueriesViewModel.targetToOpen(id)
                if (query != null && viewModel.openQuery(query)) showSaved = false
            },
            onRemove = savedQueriesViewModel::remove,
            onRetry = savedQueriesViewModel::refresh,
            onDismiss = { showSaved = false },
        )
    }
    if (saved.draft != null) {
        SaveDnsQueryDialog(
            state = saved,
            onSave = savedQueriesViewModel::save,
            onDismiss = savedQueriesViewModel::dismissSave,
        )
    }
    val context = LocalContext.current
    val proStatus = LocalProStatus.current
    val isPro by proStatus.isPro.collectAsStateWithLifecycle()
    val exportStrings: (DnsText) -> String = { context.getString(it.id, *it.args.toTypedArray()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.dns_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
                actions = {
                    state.resultQuery?.let { query ->
                        IconButton(onClick = { savedQueriesViewModel.beginSave(query) }) {
                            Icon(Icons.Default.BookmarkAdd, stringResource(R.string.dns_save_target))
                        }
                    }
                    IconButton(onClick = { showSaved = true }) {
                        Icon(Icons.Default.Bookmark, stringResource(R.string.dns_saved_targets))
                    }
                    ResultActions(
                        hasResults = state.results.isNotEmpty(),
                        isPro = isPro,
                        onCopy = { ResultExporter.copyToClipboard(context, "DNS Lookup", viewModel.buildExportText(exportStrings)) },
                        copyContentDescription = stringResource(R.string.dns_cd_copy_all),
                        onShare = { ResultExporter.shareAsText(context, "DNS Lookup Results", viewModel.buildExportText(exportStrings)) },
                        shareContentDescription = stringResource(R.string.dns_cd_share),
                    )
                },
            )
        },
    ) { padding ->
        DnsLookupContent(
            state = state,
            onDomainChanged = viewModel::onDomainChanged,
            onTypeToggled = viewModel::onTypeToggled,
            onDetailsToggled = viewModel::onDetailsToggled,
            onLookup = viewModel::lookup,
            onNavigateToTool = onNavigateToTool,
            suggestions = suggestionSources,
            modifier = Modifier.padding(padding),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
// `internal`, not `private`: the composition smoke tests render this directly.
// Still module-scoped — nothing is exposed outside :feature:dns.
internal fun DnsLookupContent(
    state: DnsLookupUiState,
    onDomainChanged: (String) -> Unit,
    onTypeToggled: (DnsRecordType) -> Unit,
    onDetailsToggled: (DnsRecordType) -> Unit,
    onLookup: () -> Unit,
    onNavigateToTool: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    suggestions: HostSuggestionSources = HostSuggestionSources(),
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = state.domain,
                onValueChange = onDomainChanged,
                modifier = Modifier
                    .fillMaxWidth()
                    .swipeToFillSuggestion(
                        suggestion = stringResource(R.string.dns_suggestion_domain),
                        enabled = state.domain.isEmpty(),
                        actionLabel = stringResource(
                            R.string.dns_action_use_example,
                            stringResource(R.string.dns_suggestion_domain),
                        ),
                        onFill = onDomainChanged,
                    ),
                label = { Text(stringResource(R.string.dns_label_domain)) },
                placeholder = { Text(stringResource(R.string.dns_placeholder_domain)) },
                singleLine = true,
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = stringResource(R.string.dns_cd_lookup),
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search,
                ),
                keyboardActions = KeyboardActions(
                    onSearch = { onLookup() },
                ),
            )
            // Fills the field and nothing more: a tap never starts a lookup.
            val chips = remember(suggestions, state.domain) { orderHostSuggestions(suggestions, state.domain) }
            Spacer(modifier = Modifier.height(8.dp))
            // Disabled, not removed, during a lookup: removing the row would move the controls under it.
            HostSuggestionChips(
                suggestions = chips,
                onPaste = { raw ->
                    val host = HostName.fromClipboard(raw)?.takeIf(::isValidDnsName)
                    if (host != null) onDomainChanged(host)
                    host != null
                },
                onPick = { onDomainChanged(it.host) },
                enabled = !state.isLoading,
            )
        }

        item {
            Text(
                text = stringResource(R.string.dns_label_record_types),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                DnsRecordType.entries.forEach { type ->
                    FilterChip(
                        selected = type in state.selectedTypes,
                        onClick = { onTypeToggled(type) },
                        label = { Text(type.displayName) },
                    )
                }
            }
        }

        item {
            Button(
                onClick = onLookup,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.isLoading,
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .height(18.dp)
                            .width(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.dns_button_lookup))
            }
        }

        state.error?.let { error ->
            item {
                Text(
                    text = when (error) {
                        is DnsError.EmptyDomain -> stringResource(R.string.dns_error_empty_domain)
                        is DnsError.NoTypes -> stringResource(R.string.dns_error_no_types)
                        is DnsError.LookupFailed -> error.message?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.dns_error_lookup_failed)
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        state.results.forEach { result ->
            val type = result.type.name
            item(key = "dns-header:$type") {
                Text(
                    text = stringResource(R.string.dns_records_header, result.type.displayName),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            item(key = "dns-summary:$type") {
                DnsSummaryCard(
                    result = result,
                    expanded = result.type in state.expandedTypes,
                    onToggle = { onDetailsToggled(result.type) },
                )
            }
            if (result is DnsTypeResult.Response) {
                items(result.answers.size, key = { i -> "dns-answer:$type:$i" }) { i ->
                    DnsResultCard(record = result.answers[i], onNavigateToTool = onNavigateToTool)
                }
                if (result.omittedAnswers > 0) {
                    item(key = "dns-omitted:$type") { OmittedRecords(result.omittedAnswers) }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun DnsText.resolve(): String = stringResource(id, *args.toTypedArray())

@Composable
private fun OmittedRecords(count: Int) {
    Text(
        text = stringResource(R.string.dns_records_omitted, count),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The outcome of one query, with server, flags and the authority section behind a toggle. */
@Composable
internal fun DnsSummaryCard(result: DnsTypeResult, expanded: Boolean, onToggle: () -> Unit) {
    val failed = result is DnsTypeResult.TransportError ||
        (result is DnsTypeResult.Response && !result.isAnswered)
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = result.summary().resolve(),
                style = MaterialTheme.typography.bodyMedium,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            when (result) {
                is DnsTypeResult.TransportError -> result.message?.let { TechnicalText(it) }
                is DnsTypeResult.Response -> {
                    if ("tc" in result.flags) {
                        Text(
                            text = stringResource(R.string.dns_summary_truncated),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (expanded) DnsResponseDetails(result)
                    TextButton(onClick = onToggle) {
                        Text(
                            stringResource(if (expanded) R.string.dns_details_hide else R.string.dns_details_show),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DnsResponseDetails(response: DnsTypeResult.Response) {
    TechnicalText(stringResource(R.string.dns_detail_server, response.server))
    if (response.flags.isNotEmpty()) {
        TechnicalText(stringResource(R.string.dns_detail_flags, response.flags.joinToString(" ")))
    }
    if (response.authority.isNotEmpty()) {
        Text(
            text = stringResource(R.string.dns_detail_authority),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
        response.authority.forEach { record ->
            TechnicalText("${record.name}  ${record.typeLabel}  ${record.value}")
            Text(
                text = stringResource(R.string.dns_ttl_label, record.ttl),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (response.omittedAuthority > 0) OmittedRecords(response.omittedAuthority)
    }
}

@Composable
private fun TechnicalText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DnsResultCard(record: DnsRecord, onNavigateToTool: (String, String) -> Unit) {
    val clipboardManager = LocalClipboardManager.current

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = record.typeLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = record.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Takes the free width, so a long name wraps instead of pushing out the TTL.
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.dns_ttl_label, record.ttl),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = record.value,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = MaterialTheme.typography.labelSmall.fontFamily,
                    ),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { clipboardManager.setText(AnnotatedString(record.value)) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.dns_cd_copy),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (record.typeLabel == DnsRecordType.A.displayName || record.typeLabel == DnsRecordType.AAAA.displayName) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    AssistChip(
                        onClick = { onNavigateToTool("ping", record.value) },
                        label = { Text(stringResource(R.string.dns_action_ping)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("portscan", record.value) },
                        label = { Text(stringResource(R.string.dns_action_port_scan)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("traceroute", record.value) },
                        label = { Text(stringResource(R.string.dns_action_traceroute)) },
                    )
                    AssistChip(
                        onClick = { onNavigateToTool("whois", record.value) },
                        label = { Text(stringResource(R.string.dns_action_whois)) },
                    )
                }
            }
        }
    }
}
