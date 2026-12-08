package com.ventouxlabs.netlens.core.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import com.ventouxlabs.netlens.core.data.model.DeviceAlertEntity
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.SaveOutcome
import com.ventouxlabs.netlens.core.data.model.UserDetails
import com.ventouxlabs.netlens.core.data.model.userDetails

@Dao
interface KnownDeviceDao {
    @Query("SELECT * FROM device_alerts ORDER BY id DESC")
    fun observeAlerts(): Flow<List<DeviceAlertEntity>>

    @Query("SELECT deviceId FROM device_alerts JOIN known_devices ON known_devices.id = deviceId WHERE device_alerts.id = :id")
    suspend fun deviceIdForAlert(id: Long): Long?

    @Insert
    suspend fun insertAlert(entry: DeviceAlertEntity)

    @Query("DELETE FROM device_alerts WHERE id NOT IN (SELECT id FROM device_alerts ORDER BY id DESC LIMIT :cap)")
    suspend fun pruneAlerts(cap: Int)

    @Transaction
    suspend fun recordAlert(entry: DeviceAlertEntity): Boolean {
        val deviceId = if (getById(entry.deviceId) != null) entry.deviceId
        else mergedInto(entry.deviceId) ?: return false
        insertAlert(entry.copy(deviceId = deviceId))
        pruneAlerts(ALERT_CAP)
        return true
    }

    @Query("SELECT * FROM known_devices ORDER BY lastSeen DESC")
    fun getAllDevices(): Flow<List<KnownDeviceEntity>>

    @Query("SELECT * FROM known_devices WHERE macAddress = :mac")
    suspend fun getByMac(mac: String): KnownDeviceEntity?

    // Fallback identity for devices with no resolvable MAC: matches an existing
    // mac-less row for the same IP so re-scans update it in place instead of
    // creating a new row every time (and so it upgrades to mac-keyed once resolved).
    @Query("SELECT * FROM known_devices WHERE ip = :ip AND macAddress IS NULL")
    suspend fun getByIpWithoutMac(ip: String): KnownDeviceEntity?

    // Candidate pool for weak merge scoring; bounded so a huge inventory cannot make a scan O(n^2).
    @Query("SELECT * FROM known_devices WHERE lastSeen >= :since ORDER BY lastSeen DESC LIMIT 500")
    suspend fun getSeenSince(since: Long): List<KnownDeviceEntity>

    @Query("SELECT * FROM known_devices WHERE isKnown = 0 ORDER BY lastSeen DESC")
    fun getUnknownDevices(): Flow<List<KnownDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(device: KnownDeviceEntity): Long

    @Query(
        "UPDATE known_devices SET hostname = :hostname, ip = :ip, vendor = :vendor, " +
            "lastSeen = :lastSeen, deviceType = :deviceType, osGuess = :osGuess, " +
            "fingerprintConfidence = :fingerprintConfidence, fingerprintEvidence = :fingerprintEvidence, " +
            "model = :model " +
            "WHERE id = :id",
    )
    suspend fun updateLastSeen(
        id: Long,
        hostname: String?,
        ip: String,
        vendor: String?,
        lastSeen: Long,
        deviceType: String?,
        osGuess: String?,
        fingerprintConfidence: Int?,
        fingerprintEvidence: String?,
        model: String?,
    )

    // Scan-derived columns only, including the per-field confidences and the display MAC: never the
    // user-authored block (customName/tags/notes/location/*Override) and never isKnown.
    @Query(
        "UPDATE known_devices SET macAddress = :macAddress, hostname = :hostname, ip = :ip, vendor = :vendor, " +
            "lastSeen = :lastSeen, deviceType = :deviceType, osGuess = :osGuess, " +
            "fingerprintConfidence = :fingerprintConfidence, typeConfidence = :typeConfidence, " +
            "osConfidence = :osConfidence, fingerprintEvidence = :fingerprintEvidence, model = :model, " +
            "networkId = :networkId WHERE id = :id",
    )
    suspend fun updateScanDetails(
        id: Long,
        macAddress: String?,
        hostname: String?,
        ip: String,
        vendor: String?,
        lastSeen: Long,
        deviceType: String?,
        osGuess: String?,
        fingerprintConfidence: Int?,
        typeConfidence: Int?,
        osConfidence: Int?,
        fingerprintEvidence: String?,
        model: String?,
        networkId: Long?,
    )

    @Query("UPDATE known_devices SET macAddress = :mac WHERE id = :id")
    suspend fun setMacAddress(id: Long, mac: String)

    /**
     * Compare-and-set for the trust flag: writes [isKnown] only while the row still holds [expected],
     * so a tap on stale UI state cannot undo a change made since. Returns the rows changed (0 or 1).
     */
    @Query("UPDATE known_devices SET isKnown = :isKnown WHERE id = :id AND isKnown = :expected")
    suspend fun setKnownIf(id: Long, isKnown: Boolean, expected: Boolean): Int

    @Query(
        "SELECT * FROM known_devices WHERE hostname LIKE '%' || :query || '%' " +
            "OR ip LIKE '%' || :query || '%' OR vendor LIKE '%' || :query || '%' " +
            "OR macAddress LIKE '%' || :query || '%'",
    )
    fun search(query: String): Flow<List<KnownDeviceEntity>>

    @Query("SELECT * FROM known_devices WHERE id = :id")
    suspend fun getById(id: Long): KnownDeviceEntity?

    /**
     * UNGUARDED: overwrites all seven user fields. Only [saveUserDetails] may call this (Room cannot
     * make a DAO method internal, so `UserDetailsWritePathTest` pins the callers); a UI calling it
     * with an editor's stale copy would silently undo a merge's fill or a newer edit.
     */
    // Deliberately excludes the scan-derived columns (hostname/ip/vendor/deviceType/osGuess/model),
    // which updateLastSeen owns — a re-scan must never clobber what the user typed.
    @Query(
        "UPDATE known_devices SET customName = :customName, tags = :tags, notes = :notes, " +
            "location = :location, deviceTypeOverride = :deviceTypeOverride, " +
            "osOverride = :osOverride, modelOverride = :modelOverride WHERE id = :id",
    )
    suspend fun updateUserDetails(
        id: Long,
        customName: String?,
        tags: String?,
        notes: String?,
        location: String?,
        deviceTypeOverride: String?,
        osOverride: String?,
        modelOverride: String?,
    )

    // Newest merge that folded [id] away; merge_log keeps loser ids after the row is deleted.
    @Query("SELECT survivorId FROM merge_log WHERE loserId = :id ORDER BY id DESC LIMIT 1")
    suspend fun survivorIdForLoser(id: Long): Long?

    /**
     * The row that now holds a merged-away [id], following a chain (A->B->C) while each survivor is
     * itself gone; null when the row was deleted, or its merge_log row was pruned or deleted with
     * the chain. Bounded: the log holds at most MERGE_LOG_CAP rows.
     */
    @Transaction
    suspend fun mergedInto(id: Long): Long? {
        var current = id
        repeat(DeviceIdentityDao.MERGE_LOG_CAP + 1) {
            val next = survivorIdForLoser(current) ?: return null
            if (getById(next) != null) return next
            current = next
        }
        return null
    }

    /**
     * Guarded save from the detail editor. [base] is the row's stored values when the editor opened;
     * a field is the user's change when [edit] differs from [base]. Writes nothing and reports
     * [SaveOutcome.Merged] / [SaveOutcome.Gone] when the row is gone, and [SaveOutcome.Conflict] when a
     * changed field was also changed underneath (a merge fill, another save). Otherwise writes only
     * the changed fields: a merge's fill of a field the user did not touch survives. The transaction
     * serialises this against `DeviceIdentityDao.mergeDevices`.
     */
    @Transaction
    suspend fun saveUserDetails(id: Long, base: UserDetails, edit: UserDetails): SaveOutcome {
        val current = getById(id)?.userDetails()
            ?: return mergedInto(id)?.let { SaveOutcome.Merged(it) } ?: SaveOutcome.Gone
        val changed = base.changedIn(edit)
        val conflicts = changed.filterTo(LinkedHashSet()) { current[it] != base[it] }
        if (conflicts.isNotEmpty()) return SaveOutcome.Conflict(conflicts)
        if (changed.isEmpty()) return SaveOutcome.Saved
        val next = current.withFieldsFrom(edit, changed)
        updateUserDetails(
            id, next.customName, next.tags, next.notes, next.location,
            next.deviceTypeOverride, next.osOverride, next.modelOverride,
        )
        return SaveOutcome.Saved
    }

    @Query("UPDATE known_devices SET networkId = :networkId WHERE id = :id")
    suspend fun setNetworkId(id: Long, networkId: Long?)

    @Query("DELETE FROM known_devices WHERE id = :id")
    suspend fun deleteRow(id: Long)

    // The device's merge chain: itself plus every loser folded into it, transitively (A->B->C).
    @Query(
        "WITH RECURSIVE chain(id) AS (SELECT :id UNION " +
            "SELECT m.loserId FROM merge_log m JOIN chain c ON m.survivorId = c.id) " +
            "DELETE FROM merge_log WHERE survivorId IN (SELECT id FROM chain)",
    )
    suspend fun deleteMergeLogChain(id: Long)

    @Query("DELETE FROM known_devices")
    suspend fun deleteAllRows()

    @Query("DELETE FROM merge_log")
    suspend fun deleteAllMergeLog()

    @Query("DELETE FROM device_alerts WHERE deviceId = :id")
    suspend fun deleteAlerts(id: Long)

    @Query("DELETE FROM device_alerts")
    suspend fun deleteAllAlerts()

    /**
     * User delete of one device. Also drops every merge_log row whose survivor is the device or any
     * loser reachable from it, so no snapshot of anything folded into it (directly or through an
     * earlier merge) outlives it; merge_log has no foreign keys, so nothing cascades there.
     */
    @Transaction
    suspend fun delete(id: Long) {
        deleteAlerts(id)
        deleteMergeLogChain(id)
        deleteRow(id)
    }

    /** "Clear inventory": every device and the whole merge_log, which snapshots their contents. */
    @Transaction
    suspend fun deleteAll() {
        deleteAllAlerts()
        deleteAllMergeLog()
        deleteAllRows()
    }

    companion object {
        const val ALERT_CAP = 200
    }
}
