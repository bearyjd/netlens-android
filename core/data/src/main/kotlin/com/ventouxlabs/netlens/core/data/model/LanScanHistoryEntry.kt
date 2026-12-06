package com.ventouxlabs.netlens.core.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "history_lanscan", indices = [Index("timestamp")])
data class LanScanHistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val ssid: String?,
    val subnet: String?,
    val deviceCount: Int,
    val devicesJson: String,
    /** Coordinates are optional: scans remain useful when location is unavailable or declined. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    /**
     * The scanned network's key (`gw-mac:`, `gw-id:` or the weak `l3:` hint that two networks can
     * share), null when the scan could not be attributed or predates this column.
     */
    val networkKey: String? = null,
    /** SSID or subnet, for display beside [networkKey]. */
    val networkLabel: String? = null,
    /**
     * True when the scan was bound to the LAN, its range was within the sweep limit and no failure
     * was reported. Not proof of wholeness: mDNS, SSDP and single-ping errors are not reported.
     */
    val complete: Boolean? = null,
)
