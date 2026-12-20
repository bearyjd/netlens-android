package com.ventouxlabs.netlens.feature.devices

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.feature.devices.model.WatchConfirm
import com.ventouxlabs.netlens.feature.devices.model.bidiIsolate

/** Asks before a network is watched; the row is written only by [onConfirm]. */
@Composable
internal fun WatchConfirmDialog(confirm: WatchConfirm, onConfirm: () -> Unit, onCancel: () -> Unit) {
    // The label is already flattened network text; the isolate keeps its direction out of the sentence.
    val name = confirm.label?.let(::bidiIsolate) ?: stringResource(R.string.devices_watch_confirm_unnamed)
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.devices_watch_confirm_title)) },
        text = {
            Column {
                if (confirm.previousLabel != null) {
                    Text(stringResource(R.string.devices_rewatch_message, bidiIsolate(confirm.previousLabel), name))
                } else {
                    Text(stringResource(R.string.devices_watch_confirm_message, name))
                }
                if (confirm.viaCertificate) {
                    Text(
                        stringResource(R.string.devices_watch_confirm_certificate),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(if (confirm.previousLabel == null) R.string.devices_watch_confirm_action else R.string.devices_rewatch))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.devices_watch_confirm_cancel))
            }
        },
    )
}
