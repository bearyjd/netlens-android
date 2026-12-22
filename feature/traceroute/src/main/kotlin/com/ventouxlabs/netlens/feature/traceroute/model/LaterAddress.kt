package com.ventouxlabs.netlens.feature.traceroute.model

const val MAX_LATER_ADDRESSES_PER_HOP = 3

/** Bounds the pings that a round adds, whatever the network answers with. */
const val MAX_LATER_ADDRESSES_PER_TRACE = 10

/**
 * An address that answered at a hop during a measuring round and is not the one the trace found
 * there. The route may have changed, or several routers may share the traffic.
 */
data class LaterAddress(
    val ip: String,
    val location: HopLocation? = null,
    /** Pings of this address alone, null when it cannot be pinged by itself. */
    val stats: HopStats? = null,
)
