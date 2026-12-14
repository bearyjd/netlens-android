package com.ventouxlabs.netlens.feature.traceroute.model

data class TracerouteHop(
    val hopNumber: Int,
    val ip: String? = null,
    val hostname: String? = null,
    val rttMs: List<Float> = emptyList(),
    val isTimeout: Boolean = false,
    /** This address reported that the destination cannot be reached, which ends the trace. */
    val isUnreachable: Boolean = false,
    val location: HopLocation? = null,
    val anomalies: List<HopAnomaly> = emptyList(),
)
