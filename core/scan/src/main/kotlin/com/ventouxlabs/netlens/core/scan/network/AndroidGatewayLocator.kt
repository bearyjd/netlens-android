package com.ventouxlabs.netlens.core.scan.network

import android.content.Context
import android.net.ConnectivityManager
import com.ventouxlabs.netlens.core.scan.engine.findLanNetwork
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.Inet4Address
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The gateway of the Wi-Fi or Ethernet (non-VPN) network, chosen the way a scan chooses its network.
 * Only the default route's IPv4 gateway counts: a looser pick could name a host that is not the router.
 */
@Singleton
class AndroidGatewayLocator @Inject constructor(
    @ApplicationContext private val context: Context,
) : GatewayLocator {

    override fun locate(): GatewayEndpoint? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val network = cm.findLanNetwork() ?: return null
        val gateway = cm.getLinkProperties(network)?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway ?: return null
        return GatewayEndpoint(gateway, network.networkHandle, network.socketFactory)
    }
}
