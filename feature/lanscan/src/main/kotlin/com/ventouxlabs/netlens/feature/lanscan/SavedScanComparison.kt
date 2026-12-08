package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import com.ventouxlabs.netlens.core.scan.model.ScanDifference
import com.ventouxlabs.netlens.core.scan.model.SnapshotHost
import com.ventouxlabs.netlens.core.scan.model.compareSnapshotHosts
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.feature.lanscan.model.ScanSnapshotDevice
import kotlinx.serialization.json.Json

internal enum class ComparisonEligibility { READY, CONFIRM_NETWORK, MISSING_NETWORK, DIFFERENT_NETWORK, SAME_SCAN }

internal fun comparisonEligibility(
    first: LanScanInventoryEntry,
    second: LanScanInventoryEntry,
): ComparisonEligibility {
    if (first.sourceEventId == second.sourceEventId) return ComparisonEligibility.SAME_SCAN
    val firstKind = keyKind(first.networkKey)
    val secondKind = keyKind(second.networkKey)
    val firstSubnet = LanScanViewModel.normalizedCidr(first.subnet)
    val secondSubnet = LanScanViewModel.normalizedCidr(second.subnet)
    if (firstKind == null || secondKind == null || firstSubnet == null || secondSubnet == null) {
        return ComparisonEligibility.MISSING_NETWORK
    }
    if (first.networkKey != second.networkKey || firstSubnet != secondSubnet) {
        return ComparisonEligibility.DIFFERENT_NETWORK
    }
    return if (firstKind.strong) ComparisonEligibility.READY else ComparisonEligibility.CONFIRM_NETWORK
}

private fun keyKind(key: String?): NetworkKey.Kind? = NetworkKey.Kind.entries.firstOrNull { kind ->
    key != null && key.startsWith(kind.prefix) && key.length > kind.prefix.length
}

internal class SavedScanPair(first: LanScanInventoryEntry, second: LanScanInventoryEntry) {
    private val ordered = listOf(first, second).sortedWith(
        compareBy<LanScanInventoryEntry> { it.capturedAt }.thenBy { it.sourceEventId },
    )
    val earlier = ordered.first()
    val later = ordered.last()
    val eligibility = comparisonEligibility(earlier, later)

    fun differences(weakNetworkConfirmed: Boolean = false): List<ScanDifference>? {
        if (eligibility != ComparisonEligibility.READY &&
            !(eligibility == ComparisonEligibility.CONFIRM_NETWORK && weakNetworkConfirmed)
        ) return null
        val earlierHosts = earlier.hosts() ?: return null
        val laterHosts = later.hosts() ?: return null
        return compareSnapshotHosts(earlierHosts, laterHosts, earlier.complete == true, later.complete == true)
    }
}

private fun LanScanInventoryEntry.hosts(): List<SnapshotHost>? = runCatching {
    Json.decodeFromString<List<ScanSnapshotDevice>>(devicesJson)
        .takeIf { it.size == deviceCount }
        ?.map { SnapshotHost(it.ip, it.macAddress) }
}.getOrNull()
