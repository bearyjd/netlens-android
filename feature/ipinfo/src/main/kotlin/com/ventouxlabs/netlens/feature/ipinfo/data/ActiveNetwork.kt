package com.ventouxlabs.netlens.feature.ipinfo.data

/** Tells one connection from the next, so that an address is never reused on another network. */
fun interface ActiveNetwork {
    /** The network the app uses now, or null when there is none. */
    fun id(): Long?
}
