package com.ventouxlabs.netlens.feature.lanscan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.scan.model.ScanChange
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SavedScanComparisonDialog(
    first: LanScanInventoryEntry,
    second: LanScanInventoryEntry,
    onDismiss: () -> Unit,
) {
    val pair = remember(first, second) { SavedScanPair(first, second) }
    var confirmed by remember(pair) { mutableStateOf(false) }
    val needsConfirmation = pair.eligibility == ComparisonEligibility.CONFIRM_NETWORK && !confirmed
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lanscan_compare_title)) },
        text = { SavedScanComparisonContent(pair, confirmed) },
        confirmButton = {
            if (needsConfirmation) {
                TextButton(onClick = { confirmed = true }) {
                    Text(stringResource(R.string.lanscan_compare_confirm))
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.lanscan_compare_close)) }
            }
        },
        dismissButton = {
            if (needsConfirmation) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.lanscan_inventory_clear_cancel)) }
            }
        },
    )
}

@Composable
internal fun SavedScanComparisonContent(pair: SavedScanPair, confirmed: Boolean) {
    var showUncertain by remember(pair) { mutableStateOf(false) }
    val message = when (pair.eligibility) {
        ComparisonEligibility.MISSING_NETWORK -> R.string.lanscan_compare_missing_network
        ComparisonEligibility.DIFFERENT_NETWORK -> R.string.lanscan_compare_different_network
        ComparisonEligibility.SAME_SCAN -> R.string.lanscan_compare_same_scan
        ComparisonEligibility.CONFIRM_NETWORK -> if (confirmed) null else R.string.lanscan_compare_weak_network
        ComparisonEligibility.READY -> null
    }
    val differences = remember(pair, confirmed) { pair.differences(confirmed)?.groupBy { it.change } }
    LazyColumn(
        modifier = Modifier.heightIn(max = 400.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(stringResource(R.string.lanscan_compare_earlier, pair.earlier.description()))
            Text(stringResource(R.string.lanscan_compare_later, pair.later.description()))
        }
        if (message != null) {
            item { Text(stringResource(message)) }
        } else if (differences == null) {
            item { Text(stringResource(R.string.lanscan_compare_unreadable)) }
        } else {
            item { Text(stringResource(R.string.lanscan_compare_caution)) }
            if (differences.isEmpty()) item { Text(stringResource(R.string.lanscan_compare_empty)) }
            for (change in ScanChange.entries) {
                val rows = differences[change] ?: continue
                item {
                    if (change == ScanChange.UNCERTAIN) {
                        TextButton(onClick = { showUncertain = !showUncertain }) {
                            val label = if (showUncertain) R.string.lanscan_compare_hide_uncertain
                            else R.string.lanscan_compare_show_uncertain
                            Text(stringResource(label, rows.size))
                        }
                    } else {
                        Text(stringResource(change.label(), rows.size), style = MaterialTheme.typography.titleSmall)
                    }
                }
                if (change != ScanChange.UNCERTAIN || showUncertain) {
                    items(rows) { row ->
                        val earlierIp = DisplayText.flatten(row.earlierIp).orEmpty()
                        val laterIp = DisplayText.flatten(row.laterIp).orEmpty()
                        val address = when {
                            change == ScanChange.ADDRESS_CHANGED ->
                                stringResource(R.string.lanscan_compare_address_pair, earlierIp, laterIp)
                            change == ScanChange.UNCERTAIN && row.laterIp == null ->
                                stringResource(R.string.lanscan_compare_earlier, earlierIp)
                            change == ScanChange.UNCERTAIN -> stringResource(R.string.lanscan_compare_later, laterIp)
                            row.laterIp == null -> earlierIp
                            else -> laterIp
                        }
                        Text(address)
                    }
                }
            }
        }
    }
}

@Composable
private fun LanScanInventoryEntry.description(): String {
    val nameAndTime = stringResource(
        R.string.lanscan_compare_snapshot, DisplayText.flatten(name).orEmpty(), savedScanCaptureTime(capturedAt),
    )
    val label = DisplayText.flatten(networkLabel) ?: return nameAndTime
    return stringResource(R.string.lanscan_compare_snapshot, nameAndTime, label)
}

@Composable
internal fun savedScanCaptureTime(capturedAt: Long): String =
    remember(capturedAt) { DateFormat.getDateTimeInstance().format(Date(capturedAt)) }

private fun ScanChange.label(): Int = when (this) {
    ScanChange.ADDRESS_CHANGED -> R.string.lanscan_compare_address_changed
    ScanChange.SAME_ADDRESS -> R.string.lanscan_compare_same_address
    ScanChange.NEW_IN_LATER -> R.string.lanscan_compare_new
    ScanChange.NOT_SEEN -> R.string.lanscan_compare_not_seen
    ScanChange.UNCERTAIN -> R.string.lanscan_compare_show_uncertain
}
