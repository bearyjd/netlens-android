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
    /** Pings of this hop's own address from the measuring rounds, null before the first round. */
    val stats: HopStats? = null,
    /** The address this TTL's probe was sent to, null when ping did not name one. */
    val probedIp: String? = null,
    /** Other addresses that answered at this TTL in the measuring rounds, in the order found. */
    val laterAddresses: List<LaterAddress> = emptyList(),
)
