package com.ventouxlabs.netlens.core.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One completed LAN throughput run. Cancelled and failed runs are never stored, so a row always
 * has a real measurement; they must not appear as zero-speed entries next to Internet speed tests.
 */
@Entity(tableName = "history_lan_throughput", indices = [Index("timestamp")])
data class LanThroughputHistoryEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    // The numeric IPv4 the run used; the policy only allows private LAN addresses.
    val host: String,
    val port: Int,
    // DIRECTION_UPLOAD or DIRECTION_DOWNLOAD.
    val direction: String,
    val requestedSeconds: Int,
    val measuredSeconds: Double,
    val bytes: Long,
    val megabitsPerSecond: Double,
) {
    companion object {
        const val DIRECTION_UPLOAD = "UPLOAD"
        const val DIRECTION_DOWNLOAD = "DOWNLOAD"
    }
}
