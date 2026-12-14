package com.ventouxlabs.netlens.feature.traceroute.model

data class TracerouteUiState(
    val host: String = "",
    val hops: List<TracerouteHop> = emptyList(),
    val isTracing: Boolean = false,
    val isGeoLoading: Boolean = false,
    val error: String? = null,
    /** Ping could not probe the host at all, so there is no hop to show for it. */
    val pingFailed: Boolean = false,
    /** A VPN answers probes itself, so there are no hops to show. */
    val vpnAnswering: Boolean = false,
    /** The host of the finished trace on screen, which can be saved as a target. */
    val completedHost: String? = null,
    /** True until a run has fully ended, including its lookups, checks and History write. */
    val isBusy: Boolean = false,
)
