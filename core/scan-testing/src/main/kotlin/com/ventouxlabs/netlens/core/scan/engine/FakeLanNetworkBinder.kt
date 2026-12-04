package com.ventouxlabs.netlens.core.scan.engine

import java.util.concurrent.atomic.AtomicInteger

/**
 * Records whether the process was "bound" while a block ran.
 *
 * The real binding cannot be exercised on the JVM, so what a test can assert is the wiring: that
 * scan work happens *inside* [withLanNetwork] rather than around it. Read [isBound] from inside a
 * fake engine to check that — see `LanScanVpnBindingTest`.
 *
 * Overlapping blocks share the binding as they do in the real binder: it lasts until the last block
 * that was told it is bound has ended.
 */
class FakeLanNetworkBinder : LanNetworkBinder {

    private val holders = AtomicInteger()

    /** True while any block that was told it is bound is still running. */
    val isBound: Boolean
        get() = holders.get() > 0

    /** How many times [withLanNetwork] has been entered. */
    var bindCount: Int = 0
        private set

    /**
     * Whether a local network exists to bind to, read as each block starts. Set to false to
     * reproduce the VPN-with-no-local-route case, where the real binder falls back to running the
     * block unbound.
     */
    var lanNetworkAvailable: Boolean = true

    override suspend fun <T> withLanNetwork(block: suspend (bound: Boolean) -> T): T {
        bindCount++
        val bound = lanNetworkAvailable
        if (bound) holders.incrementAndGet()
        return try {
            block(bound)
        } finally {
            if (bound) holders.decrementAndGet()
        }
    }
}
