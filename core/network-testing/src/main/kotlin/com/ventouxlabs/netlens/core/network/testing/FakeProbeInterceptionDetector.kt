package com.ventouxlabs.netlens.core.network.testing

import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import kotlinx.coroutines.CompletableDeferred

class FakeProbeInterceptionDetector : ProbeInterceptionDetector {

    var intercepted: Boolean = false

    /** A VPN carries the target without answering for it. An intercepting one always carries it. */
    var throughVpn: Boolean = false

    /** Set to hold every check open until it is completed. */
    var gate: CompletableDeferred<Unit>? = null

    /** Runs as a check starts, e.g. to record whether the process is bound at that moment. */
    var onCheck: () -> Unit = {}

    /** Hosts asked about through [isIntercepted]. */
    val checkedHosts = mutableListOf<String>()

    /** Hosts asked about through [routesThroughVpn]. */
    val routeCheckedHosts = mutableListOf<String>()

    override suspend fun isIntercepted(host: String): Boolean {
        checkedHosts.add(host)
        onCheck()
        gate?.await()
        return intercepted
    }

    override suspend fun routesThroughVpn(host: String): Boolean {
        routeCheckedHosts.add(host)
        onCheck()
        gate?.await()
        return throughVpn || intercepted
    }
}
