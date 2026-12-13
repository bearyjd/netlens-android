package com.ventouxlabs.netlens.core.iperf

enum class ThroughputDirection { UPLOAD, DOWNLOAD }

/** One IPv4 address configured on the Wi-Fi link, as the address bytes packed into an Int plus its prefix length. */
data class LinkSubnet(val address: Int, val prefixLength: Int)

data class ThroughputRequest(
    val host: String,
    val port: Int,
    val seconds: Int,
    val direction: ThroughputDirection,
)

/** The facts about the device's networks that the policy decides on. */
data class LanNetworkState(
    /** IPv4 addresses on the Wi-Fi link that sockets would be bound to; empty when there is no Wi-Fi network. */
    val wifiSubnets: List<LinkSubnet>,
    /** True when the app's default network is a VPN. */
    val defaultNetworkIsVpn: Boolean,
)

enum class RefusalReason {
    INVALID_ADDRESS,
    NOT_PRIVATE_ADDRESS,
    INVALID_PORT,
    INVALID_DURATION,
    NO_WIFI_NETWORK,
    VPN_ACTIVE,
    NOT_ON_WIFI_SUBNET,
    NOT_A_HOST_ADDRESS,
}

sealed interface PolicyDecision {
    data class Allowed(val address: Int) : PolicyDecision
    data class Refused(val reason: RefusalReason) : PolicyDecision
}

sealed interface ThroughputOutcome {
    data class Completed(val bytes: Long, val bitsPerSecond: Double, val seconds: Double) : ThroughputOutcome
    data object Cancelled : ThroughputOutcome
    data class Failed(val errno: Int, val message: String) : ThroughputOutcome
}
