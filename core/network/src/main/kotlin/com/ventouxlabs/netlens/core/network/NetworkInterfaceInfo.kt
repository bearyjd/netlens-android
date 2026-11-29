package com.ventouxlabs.netlens.core.network

data class NetworkInterfaceInfo(
    val ip: String,
    val prefixLength: Int,
    val interfaceName: String,
    val label: String,
    val isVpn: Boolean,
    val gateway: String? = null,
    /** A physical Wi-Fi or Ethernet network, as opposed to a VPN or cellular. */
    val isLan: Boolean = false,
)
