package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.data.dao.WatchedNetworkDao
import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import com.ventouxlabs.netlens.core.network.LocalNetworkAccess
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.routesRangeThroughVpn
import com.ventouxlabs.netlens.core.scan.DeviceInventoryRepository
import com.ventouxlabs.netlens.core.scan.engine.DeviceDiscoveryPipeline
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryEvent
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryMode
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryRequest
import com.ventouxlabs.netlens.core.scan.network.NetworkContext
import com.ventouxlabs.netlens.core.scan.network.NetworkIdentity
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.core.scan.network.NetworkKeyCanonicalizer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import javax.inject.Inject

sealed interface WatchOutcome {
    data object NoGateway : WatchOutcome
    data object CouldNotVerify : WatchOutcome
    data object NotWatched : WatchOutcome
    /**
     * Nothing recorded: probes of the watched range go into the active VPN, which either answers
     * them itself or carries them somewhere not known to be the watched network.
     */
    data object SkippedByVpn : WatchOutcome

    /** Nothing recorded: Android blocks the local network, where every device would look absent. */
    data object LocalNetworkBlocked : WatchOutcome
    data class Swept(val deviceCount: Int) : WatchOutcome
}

/**
 * The full background-watch logic, injectable and testable without WorkManager.
 * Lite sweep only: ping sweep + ARP + OUI. No NetBIOS/SSDP/mDNS, to bound battery cost.
 */
class WatchRunner @Inject constructor(
    private val networkIdentity: NetworkIdentity,
    private val watchedNetworkDao: WatchedNetworkDao,
    private val discoveryPipeline: DeviceDiscoveryPipeline,
    private val deviceInventoryRepository: DeviceInventoryRepository,
    private val networkKeyCanonicalizer: NetworkKeyCanonicalizer,
    private val interceptionDetector: ProbeInterceptionDetector,
    private val userPreferences: UserPreferencesRepository,
    private val localNetworkAccess: LocalNetworkAccess,
) {
    /** Runs once and records how it ended, so the screen can say so; the outcome is also returned. */
    suspend fun run(): WatchOutcome {
        val outcome = sweep()
        userPreferences.recordWatchRun(
            when (outcome) {
                is WatchOutcome.Swept -> WatchRunResult.SWEPT
                WatchOutcome.SkippedByVpn -> WatchRunResult.SKIPPED_BY_VPN
                WatchOutcome.LocalNetworkBlocked -> WatchRunResult.LOCAL_NETWORK_BLOCKED
                WatchOutcome.CouldNotVerify -> WatchRunResult.COULD_NOT_VERIFY
                WatchOutcome.NoGateway, WatchOutcome.NotWatched -> WatchRunResult.NOT_ON_WATCHED_NETWORK
            },
            System.currentTimeMillis(),
        )
        return outcome
    }

    private suspend fun sweep(): WatchOutcome {
        // Rows first: with nothing enabled there is nothing to match, so no network is touched at all.
        val enabled = watchedNetworkDao.getAll().filter { it.watchEnabled }
        if (enabled.isEmpty()) return WatchOutcome.NotWatched
        var keys = networkIdentity.currentNetworkKeys()
        if (keys.isEmpty()) return WatchOutcome.NoGateway
        // Before matching: the router's certificate cannot be read either, so a watched network would
        // be reported as one that could not be verified.
        if (localNetworkAccess.isDenied()) return WatchOutcome.LocalNetworkBlocked
        val currentSubnet = networkIdentity.currentSubnet()
        // Only a gateway MAC / gateway id (or an alias of one) can match a watched network: the l3
        // hint is shared by countless networks, so an l3-only match would sweep a hotel into the home inventory.
        // Unvouched keys (none strong, or strong keys that disagree) match nothing.
        var current = networkKeyCanonicalizer.currentIdentity(keys)
        val hasCandidate = currentSubnet != null && enabled.any { it.isGatewayIdRowOn(currentSubnet) }
        // A shared subnet can explain a missed check, but can never authorize a sweep.
        val missingMac = keys.none { it.isStrong } && currentSubnet != null && enabled.any {
            it.subnet == currentSubnet && NetworkKey.parse(it.identityKey)?.kind == NetworkKey.Kind.GATEWAY_MAC
        }
        val unmatched = if (hasCandidate || missingMac) WatchOutcome.CouldNotVerify else WatchOutcome.NotWatched
        if (current == null && keys.none { it.isStrong } && currentSubnet != null && hasCandidate) {
            // No MAC (ARP unreadable) but a watched network is recognised by its gateway's certificate
            // and this is its subnet: one handshake, at most once per sweep. Never while a VPN carries the
            // range, so a connection meant for the LAN gateway does not go into the tunnel.
            val (probeSubnet, probePrefix) = parseCidr(currentSubnet) ?: return WatchOutcome.NotWatched
            if (interceptionDetector.routesRangeThroughVpn(probeSubnet, probePrefix)) return skippedByVpn()
            val proof = networkIdentity.probeGatewayKey() ?: return unmatched
            keys = networkIdentity.currentNetworkKeys(gatewayProof = proof)
            current = networkKeyCanonicalizer.currentIdentity(keys)
        }
        if (current == null) return unmatched
        // A gateway-id row also needs the same subnet: l3 data is only ever an extra condition, never a grant.
        val watched = enabled.firstOrNull {
            networkKeyCanonicalizer.canonicalForKey(it.identityKey) == current &&
                (NetworkKey.parse(it.identityKey)?.kind != NetworkKey.Kind.GATEWAY_ID || it.subnet == currentSubnet)
        } ?: return unmatched

        val subnetCidr = currentSubnet ?: watched.subnet
        val (subnet, prefix) = parseCidr(subnetCidr) ?: return WatchOutcome.NotWatched
        // Not bound to the LAN, unlike a scan the user starts: the binding is process-wide, so taken
        // unprompted it would move whatever else the app is doing out of a VPN that allows bypass.
        // So a VPN that takes the probes cannot be avoided here. It answers them itself or from its
        // far side, and neither can be vouched for as the watched network: such a run is skipped.
        if (interceptionDetector.routesRangeThroughVpn(subnet, prefix)) return skippedByVpn()
        val devices = discoveryPipeline.run(DiscoveryRequest("$subnet/$prefix", DiscoveryMode.Lite))
            .filterIsInstance<DiscoveryEvent.Finished>()
            .first()
            .devices
        // Asked again, like the VPN below: access lost during the sweep cut it short.
        if (localNetworkAccess.isDenied()) return WatchOutcome.LocalNetworkBlocked
        // Asked again: a VPN turned on during the sweep would have handled the rest of it.
        if (interceptionDetector.routesRangeThroughVpn(subnet, prefix)) return skippedByVpn()
        deviceInventoryRepository.persistScan(devices, networkId = watched.id, network = NetworkContext(keys, networkIdentity.currentNetworkLabel()))
        userPreferences.setWatchSkippedByVpn(false)
        return WatchOutcome.Swept(devices.size)
    }

    /** The watch still looks switched on, so the Devices screen has to be able to say otherwise. */
    private suspend fun skippedByVpn(): WatchOutcome {
        userPreferences.setWatchSkippedByVpn(true)
        return WatchOutcome.SkippedByVpn
    }

    private fun WatchedNetworkEntity.isGatewayIdRowOn(subnet: String) =
        this.subnet == subnet && NetworkKey.parse(identityKey)?.kind == NetworkKey.Kind.GATEWAY_ID

    private fun parseCidr(cidr: String): Pair<String, Int>? {
        val parts = cidr.trim().split("/")
        if (parts.size != 2) return null
        val prefix = parts[1].toIntOrNull() ?: return null
        if (prefix < 16 || prefix > 30) return null
        val octets = parts[0].split(".")
        if (octets.size != 4 || octets.any { o -> o.toIntOrNull()?.let { it in 0..255 } != true }) return null
        return parts[0] to prefix
    }
}
