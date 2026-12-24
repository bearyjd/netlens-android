package com.ventouxlabs.netlens.feature.traceroute.model

import com.ventouxlabs.netlens.core.network.IpVersion

const val MAX_ROUNDS = 10

data class TracerouteUiState(
    val host: String = "",
    /** The choice on screen for the next trace of a name. */
    val ipVersion: IpVersion = IpVersion.AUTOMATIC,
    val hops: List<TracerouteHop> = emptyList(),
    val isTracing: Boolean = false,
    val isGeoLoading: Boolean = false,
    val error: String? = null,
    /** Nothing was traced: the name has no address of this version, which the user chose. */
    val noAddressFor: IpVersion? = null,
    /** Ping could not send a probe. Hops found before that stay on screen. */
    val pingFailed: Boolean = false,
    /** A VPN answers probes itself, so there are no hops to show. */
    val vpnAnswering: Boolean = false,
    /** The host of the finished trace on screen, which can be saved as a target. */
    val completedHost: String? = null,
    /** True until a run has fully ended, including its lookups, checks and History write. */
    val isBusy: Boolean = false,
    /** Measuring rounds finished for the trace on screen. */
    val rounds: Int = 0,
    val isMeasuring: Boolean = false,
    /** Nothing was traced: the target is on the local network, which Android blocks for this app. */
    val localNetworkBlocked: Boolean = false,
    /** Addresses the last measuring round left out because Android blocks the local network. */
    val blockedHops: Set<String> = emptySet(),
    /** Access came back since [blockedHops] were left out, so the user has nothing left to allow. */
    val localAccessRestored: Boolean = false,
)
