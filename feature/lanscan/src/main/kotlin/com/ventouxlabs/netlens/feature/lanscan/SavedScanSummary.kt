package com.ventouxlabs.netlens.feature.lanscan

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import com.ventouxlabs.netlens.core.scan.model.ScanChange
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SavedScanSummary(
    val earlierId: Long,
    val laterId: Long,
    val changes: Int,
    val uncertain: Int,
)

// Saving an old event again must neither advance the timeline nor compare it with itself.
internal fun latestSavedSummary(scans: List<LanScanInventoryEntry>): SavedScanSummary? {
    val order = compareBy<LanScanInventoryEntry> { it.capturedAt }.thenBy { it.sourceEventId }.thenBy { it.id }
    val later = scans.maxWithOrNull(order) ?: return null
    val earlier = scans.asSequence().filter { it.sourceEventId != later.sourceEventId }
        .maxWithOrNull(order) ?: return null
    if (earlier.complete != true || later.complete != true || NetworkKey.parse(later.networkKey) == null) return null
    // The automatic preview can never provide the user's weak-network confirmation.
    val rows = SavedScanPair(earlier, later).differences() ?: return null
    if (rows.isEmpty()) return null
    var changes = 0
    var uncertain = 0
    for (row in rows) {
        when (row.change) {
            ScanChange.ADDRESS_CHANGED, ScanChange.NEW_IN_LATER, ScanChange.NOT_SEEN -> changes++
            ScanChange.UNCERTAIN -> uncertain++
            ScanChange.SAME_ADDRESS -> Unit
        }
    }
    return SavedScanSummary(earlier.id, later.id, changes, uncertain)
}

@Composable
internal fun rememberSavedSummary(scans: List<LanScanInventoryEntry>): SavedScanSummary? {
    // Drop old IDs immediately when a snapshot is added or removed. Decode off the UI thread.
    val result = remember(scans) { mutableStateOf<SavedScanSummary?>(null) }
    LaunchedEffect(scans) {
        result.value = withContext(Dispatchers.Default) { latestSavedSummary(scans) }
    }
    return result.value
}

@Composable
internal fun SavedScanSummaryCard(summary: SavedScanSummary, onSeeAll: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                stringResource(R.string.lanscan_changes_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                stringResource(R.string.lanscan_changes_counts, summary.changes, summary.uncertain),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onSeeAll) {
                Text(stringResource(R.string.lanscan_changes_see_all))
            }
        }
    }
}
