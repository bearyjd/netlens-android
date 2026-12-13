package com.ventouxlabs.netlens.core.iperf

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.Inet4Address

/** Reads the Wi-Fi link and the default network's VPN state from the system. */
class ConnectivityLanNetworkSource(private val connectivity: ConnectivityManager) : LanNetworkSource {
    override fun snapshot(): LanSnapshot {
        val active = connectivity.activeNetwork
        val activeCaps = active?.let { connectivity.getNetworkCapabilities(it) }
        val defaultIsVpn = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

        val wifi = connectivity.allNetworks.firstOrNull { it.isPlainWifi() }
        val subnets = wifi?.let { network ->
            connectivity.getLinkProperties(network)?.linkAddresses.orEmpty().mapNotNull { link ->
                val address = link.address as? Inet4Address ?: return@mapNotNull null
                val packed = address.address.fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }
                LinkSubnet(packed, link.prefixLength)
            }
        }.orEmpty()
        return LanSnapshot(
            state = LanNetworkState(wifiSubnets = subnets, defaultNetworkIsVpn = defaultIsVpn),
            wifiNetworkHandle = if (subnets.isEmpty()) 0L else wifi?.networkHandle ?: 0L,
        )
    }

    private fun Network.isPlainWifi(): Boolean {
        val caps = connectivity.getNetworkCapabilities(this) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }
}
