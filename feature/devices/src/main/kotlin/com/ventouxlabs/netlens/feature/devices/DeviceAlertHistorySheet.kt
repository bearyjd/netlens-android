package com.ventouxlabs.netlens.feature.devices

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.core.data.model.DeviceAlertEntity
import com.ventouxlabs.netlens.core.data.model.DeviceAlertKind
import com.ventouxlabs.netlens.core.network.DisplayText
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceAlertHistorySheet(
    alerts: List<DeviceAlertEntity>?,
    onDismiss: () -> Unit,
    onOpenDevice: (Long) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        DeviceAlertHistoryContent(alerts, onOpenDevice)
    }
}

@Composable
internal fun DeviceAlertHistoryContent(alerts: List<DeviceAlertEntity>?, onOpenDevice: (Long) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
            stringResource(R.string.devices_alert_history),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        when {
            alerts == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            alerts.isEmpty() -> Text(
                stringResource(R.string.devices_alert_empty),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            else -> LazyColumn {
                items(alerts, key = { it.id }) { alert ->
                    val ip = DisplayText.flatten(alert.ip).orEmpty()
                    val name = DisplayText.flatten(alert.name) ?: ip
                    val vendor = DisplayText.flatten(alert.vendor)
                    val time = remember(alert.occurredAt) {
                        DateFormat.getDateTimeInstance().format(Date(alert.occurredAt))
                    }
                    val kind = when (alert.kind) {
                        DeviceAlertKind.NEW_DEVICE -> R.string.devices_alert_new
                        DeviceAlertKind.IDENTITY_CONFLICT -> R.string.devices_alert_conflict
                    }
                    ListItem(
                        modifier = Modifier.clickable(role = Role.Button) { onOpenDevice(alert.id) },
                        headlineContent = { Text(name) },
                        overlineContent = { Text(stringResource(kind)) },
                        supportingContent = {
                            Column {
                                if (ip != name) Text(ip)
                                if (vendor != null) Text(vendor)
                                Text(time)
                            }
                        },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
