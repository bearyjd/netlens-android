package com.ventouxlabs.netlens.core.scan.engine

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Binds the process to a Wi-Fi or Ethernet network for the duration of a scan.
 *
 * See [LanNetworkBinder] for why the binding is process-wide and what it costs, and
 * [ReferenceCountedLanBinder] for how overlapping callers share it. A singleton because the count of
 * holders lives in this instance.
 */
@Singleton
class LanNetworkBinderImpl private constructor(
    binder: LanNetworkBinder,
) : LanNetworkBinder by binder {

    @Inject
    constructor(@ApplicationContext context: Context) :
        this(ReferenceCountedLanBinder(AndroidProcessNetworks(context)))
}

private class AndroidProcessNetworks(private val context: Context) : ProcessNetworks<Network> {

    private val connectivityManager: ConnectivityManager?
        get() = context.getSystemService(ConnectivityManager::class.java)

    override fun findLanNetwork(): Network? = connectivityManager?.findLanNetwork()

    override fun isLanNetwork(network: Network): Boolean = connectivityManager?.isLanNetwork(network) == true

    override fun boundNetwork(): Network? = connectivityManager?.boundNetworkForProcess

    override fun bind(network: Network?): Boolean = connectivityManager?.bindProcessToNetwork(network) == true
}

/**
 * Picks a network that carries the local subnet. Shared with the network-identity reader so the
 * network a scan binds to and the one it is attributed to are chosen the same way.
 */
internal fun ConnectivityManager.findLanNetwork(): Network? = allNetworks.firstOrNull { isLanNetwork(it) }

/**
 * `NOT_VPN` is the load-bearing part: a VPN network can also report `TRANSPORT_WIFI` when it
 * runs over Wi-Fi, so matching on transport alone would happily select the tunnel this exists
 * to avoid.
 */
private fun ConnectivityManager.isLanNetwork(network: Network): Boolean {
    val capabilities = getNetworkCapabilities(network) ?: return false
    val isLanTransport =
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    return isLanTransport && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
}
