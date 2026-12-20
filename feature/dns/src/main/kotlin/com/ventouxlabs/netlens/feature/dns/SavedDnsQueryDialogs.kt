package com.ventouxlabs.netlens.feature.dns

import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.DisplayText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun SaveDnsQueryDialog(
    state: SavedDnsQueriesState,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(state.draft) {
        val host = state.draft?.domain
        mutableStateOf(host?.takeIf { it.length <= 512 }?.let(HostName::sanitize)?.let(DisplayText::flatten).orEmpty())
    }
    val pending = state.pendingSave
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dns_save_target)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pending?.name ?: name,
                    onValueChange = { name = it },
                    enabled = pending == null,
                    singleLine = true,
                    label = { Text(stringResource(R.string.dns_target_name)) },
                )
                if (state.saving) {
                    LinearProgressIndicator()
                } else if (pending != null) {
                    TargetError(R.string.dns_target_save_failed)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(pending?.name ?: name) },
                enabled = !state.saving && (pending != null || name.isNotBlank()),
            ) {
                Text(stringResource(if (pending == null) R.string.dns_target_save else R.string.dns_target_retry))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.saving) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@Composable
internal fun SavedDnsQueriesDialog(
    state: SavedDnsQueriesState,
    canOpen: Boolean,
    onOpen: (String) -> Unit,
    onRun: (String) -> Unit,
    onRemove: (String) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val targets = state.targets
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dns_saved_targets)) },
        text = {
            when {
                state.readFailed -> Column {
                    TargetError(R.string.dns_target_read_failed)
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.dns_target_retry)) }
                }
                targets == null -> LinearProgressIndicator()
                targets.isEmpty() -> Text(stringResource(R.string.dns_no_saved_targets))
                else -> LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(targets, key = { it.id }) { target ->
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(target.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = stringResource(
                                            R.string.dns_target_options,
                                            target.options.domain,
                                            target.options.recordTypes.sorted().joinToString(),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                TextButton(
                                    onClick = { onOpen(target.id) },
                                    enabled = canOpen && target.id !in state.removing,
                                ) {
                                    Text(stringResource(R.string.dns_target_open))
                                }
                                IconButton(
                                    onClick = { onRemove(target.id) },
                                    enabled = target.id !in state.removing,
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        stringResource(R.string.dns_target_remove, target.name),
                                    )
                                }
                            }
                            TextButton(
                                onClick = { onRun(target.id) },
                                enabled = canOpen && target.id !in state.removing,
                            ) {
                                Text(stringResource(R.string.dns_open_and_run))
                            }
                            if (target.id in state.failedRemovals) {
                                TargetError(R.string.dns_target_remove_failed)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) }
        },
    )
}

@Composable
private fun TargetError(message: Int) {
    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
}
