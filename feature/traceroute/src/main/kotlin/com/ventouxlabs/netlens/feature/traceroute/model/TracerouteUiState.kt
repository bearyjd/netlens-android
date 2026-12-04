package com.ventouxlabs.netlens.feature.traceroute.model

data class TracerouteUiState(
    val host: String = "",
    val hops: List<TracerouteHop> = emptyList(),
    val isTracing: Boolean = false,
    val isGeoLoading: Boolean = false,
    val error: String? = null,
    /** A VPN answers probes itself, so there are no hops to show. */
    val vpnAnswering: Boolean = false,
)
