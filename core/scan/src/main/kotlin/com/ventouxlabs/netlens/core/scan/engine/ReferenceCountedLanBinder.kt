package com.ventouxlabs.netlens.core.scan.engine

/** The platform calls [ReferenceCountedLanBinder] makes, so its counting is testable on the JVM. */
internal interface ProcessNetworks<N : Any> {
    /** A local network to bind to, if there is one. */
    fun findLanNetwork(): N?

    /** Whether [network] still exists and is still a local network. */
    fun isLanNetwork(network: N): Boolean

    /** What the process is bound to now, or null when unbound. */
    fun boundNetwork(): N?

    /** Binds the process to [network], or unbinds it for null. False leaves the binding unchanged. */
    fun bind(network: N?): Boolean
}

/**
 * Shares one process-wide binding between overlapping callers.
 *
 * The first holder to bind remembers what the process was bound to before, and the last holder to
 * leave puts that back. Callers that each saved and restored the binding themselves would unbind one
 * another, or leave the process pinned to the LAN after all of them had gone.
 *
 * Counting only works within one instance, so the app must hold exactly one.
 */
internal class ReferenceCountedLanBinder<N : Any>(
    private val networks: ProcessNetworks<N>,
) : LanNetworkBinder {

    private val lock = Any()

    // All guarded by [lock]. [held] and [original] mean something only while [holders] is above zero.
    private var holders = 0
    private var held: N? = null
    private var original: N? = null

    override suspend fun <T> withLanNetwork(block: suspend (bound: Boolean) -> T): T {
        val bound = acquire()
        return try {
            block(bound)
        } finally {
            if (bound) release()
        }
    }

    /** True when the caller now holds the binding and must [release] it. */
    private fun acquire(): Boolean {
        synchronized(lock) {
            val current = networks.boundNetwork()
            val shared = held
            val canShare = holders > 0 && shared != null && shared == current && networks.isLanNetwork(shared)
            if (!canShare) {
                // Nobody holds it, or what they hold has since gone away. A failure is not
                // remembered, so the next caller tries again.
                val lan = networks.findLanNetwork() ?: return false
                // False if the network went invalid after it was found, e.g. Wi-Fi dropped.
                if (!networks.bind(lan)) return false
                if (holders == 0) original = current
                held = lan
            }
            holders++
            return true
        }
    }

    private fun release() {
        synchronized(lock) {
            holders--
            if (holders > 0) return
            val restore = original
            original = null
            held = null
            // The original network may be gone by now. Unbound is better than pinned to the LAN.
            if (!networks.bind(restore)) networks.bind(null)
        }
    }
}
