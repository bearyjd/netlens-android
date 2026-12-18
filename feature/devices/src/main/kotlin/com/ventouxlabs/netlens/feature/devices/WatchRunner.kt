package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.data.dao.WatchedNetworkDao
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.routesRangeThroughVpn
import com.ventouxlabs.netlens.core.scan.DeviceInventoryRepository
import com.ventouxlabs.netlens.core.scan.engine.DeviceDiscoveryPipeline
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryEvent
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryMode
import com.ventouxlabs.netlens.core.scan.engine.DiscoveryRequest
import com.ventouxlabs.netlens.core.scan.network.NetworkContext
import com.ventouxlabs.netlens.core.scan.network.NetworkIdentity
import com.ventouxlabs.netlens.core.scan.network.NetworkKeyCanonicalizer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import javax.inject.Inject

sealed interface WatchOutcome {
    data object NoGateway : WatchOutcome
    data object NotWatched : WatchOutcome
    /**
     * Nothing recorded: probes of the watched range go into the active VPN, which either answers
     * them itself or carries them somewhere not known to be the watched network.
     */
    data object SkippedByVpn : WatchOutcome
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
) {
    /** Runs once and records how it ended, so the screen can say so; the outcome is also returned. */
    suspend fun run(): WatchOutcome {
        val outcome = sweep()
        userPreferences.recordWatchRun(
            when (outcome) {
                is WatchOutcome.Swept -> WatchRunResult.SWEPT
                WatchOutcome.SkippedByVpn -> WatchRunResult.SKIPPED_BY_VPN
                WatchOutcome.NoGateway, WatchOutcome.NotWatched -> WatchRunResult.NOT_ON_WATCHED_NETWORK
            },
            System.currentTimeMillis(),
        )
        return outcome
    }

    private suspend fun sweep(): WatchOutcome {
        val keys = networkIdentity.currentNetworkKeys()
        if (keys.isEmpty()) return WatchOutcome.NoGateway
        // Only a gateway MAC / gateway id (or an alias of one) can match a watched network: the l3
        // hint is shared by countless networks, so an l3-only match would sweep a hotel into the home inventory.
        // Unvouched keys (none strong, or strong keys that disagree) match nothing.
        val current = networkKeyCanonicalizer.currentIdentity(keys) ?: return WatchOutcome.NotWatched
        val watched = watchedNetworkDao.getAll().firstOrNull { networkKeyCanonicalizer.canonicalForGatewayMac(it.gatewayMac) == current }
        if (watched == null || !watched.watchEnabled) return WatchOutcome.NotWatched

        val subnetCidr = networkIdentity.currentSubnet() ?: watched.subnet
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
