package com.ventouxlabs.netlens.core.scan

import com.ventouxlabs.netlens.core.data.TransactionRunner
import com.ventouxlabs.netlens.core.data.dao.DeviceIdentifierDao
import com.ventouxlabs.netlens.core.data.dao.DeviceIdentityDao
import com.ventouxlabs.netlens.core.data.dao.DeviceMergeDecisionDao
import com.ventouxlabs.netlens.core.data.dao.DeviceObservationDao
import com.ventouxlabs.netlens.core.data.dao.DeviceSightingDao
import com.ventouxlabs.netlens.core.data.dao.KnownDeviceDao
import com.ventouxlabs.netlens.core.data.model.DeviceAlertEntity
import com.ventouxlabs.netlens.core.data.model.DeviceAlertKind
import com.ventouxlabs.netlens.core.data.model.DeviceIdentifierEntity
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.MergeKind
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.scan.identity.DeviceIdentifierRecorder
import com.ventouxlabs.netlens.core.scan.identity.DeviceIdentityResolver
import com.ventouxlabs.netlens.core.scan.identity.IdentityPolicy
import com.ventouxlabs.netlens.core.scan.identity.MergePreview
import com.ventouxlabs.netlens.core.scan.identity.MergeSuggestion
import com.ventouxlabs.netlens.core.scan.identity.ResolveOptions
import com.ventouxlabs.netlens.core.scan.identity.ResolvedDevice
import com.ventouxlabs.netlens.core.scan.identity.Resolution
import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.network.NetworkContext
import com.ventouxlabs.netlens.core.scan.network.NetworkKeyCanonicalizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.logging.Logger
import javax.inject.Inject
import javax.inject.Singleton

interface DeviceInventoryRepository {
    /**
     * Persists a scan's devices into the known-device inventory, tagging each row with
     * [networkId] (null for ad-hoc foreground scans). Calls [NewDeviceNotifier.notifyNew] once, after
     * the whole scan is persisted, with the genuinely new rows (new devices and newly inserted
     * identifier-conflict rows), and not at all when there are none; never for a re-seen device or a
     * merge. Shared by foreground LanScan and the background watch.
     *
     * The first scan of a watched network ([networkId] non-null and no device ever seen under the
     * scan's canonical network key) is a baseline: its devices are recorded but raise no
     * notification and no alert-history row. A scan with [networkId] null is never a baseline.
     *
     * [network] says which network the scan ran on: sightings and NETWORK-scoped identifiers are
     * stored under its canonical key and its label. With no keys every scan shares one fallback key.
     */
    suspend fun persistScan(devices: List<LanDevice>, networkId: Long?, network: NetworkContext = NetworkContext.NONE)

    /**
     * The key a saved snapshot of a scan on [network] records. Read-only. The canonical strong key
     * when there is one and the strong keys agree, null when they disagree; with no strong key, the
     * weak `l3` hint as it is. Null for an unattributed scan.
     */
    suspend fun snapshotNetworkKey(network: NetworkContext): String?

    /** Possible duplicates the resolver or the user's scans found, strongest first; read from `SUGGESTED` decisions. */
    val pendingMergeSuggestions: Flow<List<MergeSuggestion.BetweenRows>>

    /**
     * Merges the suggested pair as a user-confirmed merge: the older row survives, tags and notes are
     * combined (`mergeUserFields`), its other user-authored fields win and the other row's fill only
     * empty ones. [isKnown] is the user's trust choice and
     * defaults to the survivor's. False (nothing changed) when the pair is no longer a pending
     * suggestion, a row is gone, the merge would delete a row the user marked DISTINCT, or the rows'
     * `isKnown` differ and no [isKnown] choice was passed (trust is never decided for the user).
     *
     * [expectedSurvivorId] and [previewHash] ([MergePreview.hash]) pin what the user was shown: inside
     * the transaction the merge is refused (false) when the survivor differs or the hash no longer
     * matches, i.e. a row or identifier changed after the preview.
     */
    suspend fun acceptSuggestion(pair: MergeSuggestion.BetweenRows, isKnown: Boolean?, expectedSurvivorId: Long, previewHash: Int): Boolean

    /** The identifiers [deviceId] owns, for showing what a merge would move. */
    suspend fun identifiersFor(deviceId: Long): List<DeviceIdentifierEntity>

    /**
     * Records the pair (low id first) as DISTINCT: never suggested or auto-merged again. False, writing
     * nothing, unless the pair is currently a pending suggestion between two existing rows.
     */
    suspend fun rejectSuggestion(pair: MergeSuggestion.BetweenRows): Boolean
}

@Singleton
class DeviceInventoryRepositoryImpl @Inject constructor(
    private val knownDeviceDao: KnownDeviceDao,
    private val newDeviceNotifier: NewDeviceNotifier,
    private val resolver: DeviceIdentityResolver,
    private val recorder: DeviceIdentifierRecorder,
    private val identifierDao: DeviceIdentifierDao,
    private val identityDao: DeviceIdentityDao,
    private val observationDao: DeviceObservationDao,
    private val sightingDao: DeviceSightingDao,
    private val decisionDao: DeviceMergeDecisionDao,
    private val transactions: TransactionRunner,
    private val autoMergeSetting: AutoMergeSetting,
    private val networkKeys: NetworkKeyCanonicalizer,
) : DeviceInventoryRepository {

    // Foreground scan, background watch and the user's merge decisions share one process and one
    // inventory; every write below runs under this lock.
    private val writeLock = Mutex()

    override val pendingMergeSuggestions: Flow<List<MergeSuggestion.BetweenRows>> =
        decisionDao.observeSuggestions().map { rows ->
            rows.map {
                MergeSuggestion.BetweenRows(it.deviceIdLow, it.deviceIdHigh, it.score, it.reasons.orEmpty().split(',').filter(String::isNotEmpty))
            }
        }

    override suspend fun snapshotNetworkKey(network: NetworkContext): String? =
        if (network.keys.any { it.isStrong }) {
            networkKeys.currentIdentity(network.keys)
        } else {
            network.keys.firstOrNull()?.key
        }

    override suspend fun persistScan(devices: List<LanDevice>, networkId: Long?, network: NetworkContext) = writeLock.withLock {
        if (devices.isEmpty()) return@withLock
        val now = System.currentTimeMillis()
        val canonical = networkKeys.canonicalize(network.keys, now)
        // Decided before anything of this scan is written: the first row would end the baseline.
        val baseline = networkId != null && !sightingDao.hasAnyForNetwork(canonical)
        val run = ScanRun(networkId, now, canonical, network.label, ResolveOptions(autoMergeSetting.isEnabled()), baseline)
        try {
            val first = resolver.resolve(devices, canonical, run.now, run.options)
            first.newConflictRows.forEach { recordAndNotify(it, DeviceAlertKind.IDENTITY_CONFLICT, run) }
            for (resolved in first.devices) {
                persist(resolved, first.suggestions.forNewDevice(resolved), run)
            }
        } finally {
            // Also when the scan fails midway: rows already recorded as alerts are still announced.
            // A failing notification must not replace the scan's own failure or cancellation.
            if (run.fresh.isNotEmpty()) {
                try {
                    newDeviceNotifier.notifyNew(run.fresh.toList())
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
        }
    }

    private class ScanRun(
        val networkId: Long?,
        val now: Long,
        val canonicalKey: String,
        val networkLabel: String?,
        val options: ResolveOptions,
        /** First scan of a watched network: record devices, raise no alerts. */
        val baseline: Boolean,
    ) {
        /** Rows this scan genuinely created and recorded an alert for, notified together at its end. */
        val fresh = mutableListOf<KnownDeviceEntity>()
    }

    /**
     * Applies one resolved device. A lost insert race (another writer owns one of its identifiers)
     * re-resolves it, at most [MAX_ATTEMPTS] times in all, and then gives up on the device for this
     * scan: it is never inserted by another route, so a failure can cost an alert for one scan but
     * never a duplicate row.
     */
    private suspend fun persist(initial: ResolvedDevice, initialSuggestions: List<MergeSuggestion.ForNewDevice>, run: ScanRun) {
        var resolved = initial
        var suggestions = initialSuggestions
        for (attempt in 1..MAX_ATTEMPTS) {
            if (apply(resolved, suggestions, run)) return
            if (attempt < MAX_ATTEMPTS) {
                val again = reResolve(resolved, run)
                resolved = again.first
                suggestions = again.second
            }
        }
        // Neither text nor ids of the device go in the log: they are hostile input.
        logger.warning("Skipped a scanned device after $MAX_ATTEMPTS lost insert races")
    }

    private suspend fun apply(resolved: ResolvedDevice, suggestions: List<MergeSuggestion.ForNewDevice>, run: ScanRun): Boolean =
        when (val resolution = resolved.resolution) {
            Resolution.New -> insertNew(resolved, suggestions, run)
            is Resolution.Existing -> update(resolution.deviceId, resolved, run)
            is Resolution.Ambiguous -> update(resolution.attachedTo, resolved, run)
            is Resolution.Conflict -> update(resolution.deviceId, resolved, run)
        }

    /**
     * Resolves [resolved]'s device again alone. The claims the first pass refused stay refused (the
     * device is re-offered only what it owned), otherwise a claim contested within the scan could
     * now match the winner's row and silently absorb the device.
     */
    private suspend fun reResolve(resolved: ResolvedDevice, run: ScanRun): Pair<ResolvedDevice, List<MergeSuggestion.ForNewDevice>> {
        val device = resolved.device.copy(identifiers = resolved.ownedIdentifiers)
        val result = resolver.resolve(listOf(device), run.canonicalKey, run.now, run.options)
        result.newConflictRows.forEach { recordAndNotify(it, DeviceAlertKind.IDENTITY_CONFLICT, run) }
        val again = result.devices.single()
        return again.copy(untrustedClaims = again.untrustedClaims + resolved.untrustedClaims) to result.suggestions.forNewDevice(again)
    }

    private suspend fun update(deviceId: Long, resolved: ResolvedDevice, run: ScanRun): Boolean = transactions.run {
        val row = knownDeviceDao.getById(deviceId) ?: return@run false // deleted since resolve: resolve again
        val locked = resolved.ownershipLocked
        // A locked row keeps its display MAC too: it is derived from identifiers the row must not gain.
        val scanned = row.withScan(resolved.device, run.now, run.networkId).let { if (locked) it.copy(macAddress = row.macAddress) else it }
        knownDeviceDao.updateScanDetails(
            id = deviceId, macAddress = scanned.macAddress, hostname = scanned.hostname, ip = scanned.ip,
            vendor = scanned.vendor, lastSeen = scanned.lastSeen, deviceType = scanned.deviceType,
            osGuess = scanned.osGuess, fingerprintConfidence = scanned.fingerprintConfidence,
            typeConfidence = scanned.typeConfidence, osConfidence = scanned.osConfidence,
            fingerprintEvidence = scanned.fingerprintEvidence, model = scanned.model, networkId = scanned.networkId,
        )
        recorder.record(deviceId, resolved.ownedIdentifiers, run.canonicalKey, run.now, insertNew = !locked)
        resolved.observationEntities(run.now).forEach { observationDao.upsert(it.copy(deviceId = deviceId)) }
        observationDao.trimToStrongest(deviceId, IdentityPolicy.MAX_OBSERVATIONS)
        sightingDao.upsert(resolved.sighting(deviceId, run.canonicalKey, run.networkLabel, run.now))
        true
    }

    private suspend fun insertNew(resolved: ResolvedDevice, suggestions: List<MergeSuggestion.ForNewDevice>, run: ScanRun): Boolean {
        val row = resolved.newRow(run.now, run.networkId)
        // The resolver's IP-only fallback applies to a device offering nothing but MACs (always, with the kill switch off).
        val ipFallback = !run.options.autoMerge || resolved.ownedIdentifiers.all { IdentityPolicy.isMac(it.kind) }
        val id = transactions.run {
            // An earlier reading in this same scan may have just created the row this fallback would now find.
            if (ipFallback && knownDeviceDao.getByIpWithoutMac(row.ip) != null) return@run DeviceIdentityDao.DUPLICATE
            val inserted = identityDao.insertDeviceWithIdentifiers(
                row, resolved.identifierEntities(run.canonicalKey, run.now), resolved.observationEntities(run.now), dedupeByMac = false,
            )
            if (inserted != DeviceIdentityDao.DUPLICATE) {
                observationDao.trimToStrongest(inserted, IdentityPolicy.MAX_OBSERVATIONS)
                sightingDao.upsert(resolved.sighting(inserted, run.canonicalKey, run.networkLabel, run.now))
            }
            inserted
        }
        if (id == DeviceIdentityDao.DUPLICATE) return false
        recordAndNotify(row.copy(id = id), DeviceAlertKind.NEW_DEVICE, run)
        suggestions.forEach { resolver.persistSuggestion(id, it, run.now) }
        return true
    }

    private suspend fun recordAndNotify(device: KnownDeviceEntity, kind: DeviceAlertKind, run: ScanRun) {
        if (run.baseline) return
        val ip = DisplayText.flatten(device.ip).orEmpty()
        val recorded = knownDeviceDao.recordAlert(
            DeviceAlertEntity(
                deviceId = device.id,
                occurredAt = run.now,
                kind = kind,
                name = DisplayText.flatten(device.hostname) ?: ip,
                ip = ip,
                vendor = DisplayText.flatten(device.vendor),
            ),
        )
        if (recorded) run.fresh.add(device)
    }

    private fun List<MergeSuggestion>.forNewDevice(resolved: ResolvedDevice) =
        filterIsInstance<MergeSuggestion.ForNewDevice>().filter { it.device == resolved.device }

    override suspend fun identifiersFor(deviceId: Long): List<DeviceIdentifierEntity> = identifierDao.getForDevice(deviceId)

    override suspend fun acceptSuggestion(
        pair: MergeSuggestion.BetweenRows,
        isKnown: Boolean?,
        expectedSurvivorId: Long,
        previewHash: Int,
    ): Boolean = writeLock.withLock {
        transactions.run {
            if (decisionDao.get(pair.deviceIdLow, pair.deviceIdHigh)?.decision != SUGGESTED) return@run false
            val low = knownDeviceDao.getById(pair.deviceIdLow) ?: return@run false
            val high = knownDeviceDao.getById(pair.deviceIdHigh) ?: return@run false
            val (survivor, loser) = MergePreview.survivorAndLoser(low, high)
            // The user confirmed a specific preview: anything that changed since is not what they saw.
            if (survivor.id != expectedSurvivorId) return@run false
            if (MergePreview.hash(survivor, loser, identifierDao.getForDevice(loser.id)) != previewHash) return@run false
            // Deleting the loser would cascade away its DISTINCT edges to third rows: refuse instead.
            if (decisionDao.touchesDistinct(listOf(loser.id))) return@run false
            // Differing trust is never decided for the user.
            if (isKnown == null && survivor.isKnown != loser.isKnown) return@run false
            val merged = identityDao.mergeDevices(survivor.id, loser.id, isKnown ?: survivor.isKnown, MergeKind.USER)
            if (merged) observationDao.trimToStrongest(survivor.id, IdentityPolicy.MAX_OBSERVATIONS)
            merged
        }
    }

    override suspend fun rejectSuggestion(pair: MergeSuggestion.BetweenRows): Boolean = writeLock.withLock {
        if (pair.deviceIdLow >= pair.deviceIdHigh) return@withLock false
        transactions.run {
            if (decisionDao.get(pair.deviceIdLow, pair.deviceIdHigh)?.decision != SUGGESTED) return@run false
            if (knownDeviceDao.getById(pair.deviceIdLow) == null || knownDeviceDao.getById(pair.deviceIdHigh) == null) return@run false
            decisionDao.setDistinct(pair.deviceIdLow, pair.deviceIdHigh, System.currentTimeMillis())
            true
        }
    }

    private companion object {
        val logger: Logger = Logger.getLogger("DeviceInventory")
        const val MAX_ATTEMPTS = 3
        const val SUGGESTED = "SUGGESTED"
    }
}
