package com.ventouxlabs.netlens.core.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** An immutable inventory snapshot promoted from one completed LAN scan event. */
@Entity(tableName = "lan_scan_inventories", indices = [Index("createdAt")])
data class LanScanInventoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val sourceEventId: Long,
    val capturedAt: Long,
    val subnet: String?,
    val deviceCount: Int,
    val devicesJson: String,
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
