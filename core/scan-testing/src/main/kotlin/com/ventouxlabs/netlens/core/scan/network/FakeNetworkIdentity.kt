package com.ventouxlabs.netlens.core.scan.network

open class FakeNetworkIdentity : NetworkIdentity {
    var gatewayMac: String? = null
    var gatewayIp: String? = null
    var subnet: String? = null
    var ssid: String? = null

    /** What [probeGatewayKey] answers with, once the MAC is unreadable; null is "could not be proven". */
    var gatewayKey: NetworkKey? = null

    /** Every [probeGatewayKey] call that got as far as asking for a key: a readable MAC never does. */
    var probeCalls = 0

    /** Snapshots handed out first, in order, before reading the fields: lets a test move networks mid-scan. */
    val scriptedSnapshots: ArrayDeque<NetworkSnapshot> = ArrayDeque()

    /** Every [snapshot] call, in order. */
    val snapshotsTaken = mutableListOf<NetworkSnapshot>()

    override suspend fun currentGatewayMac(): String? = gatewayMac
    override fun currentGatewayIp(): String? = gatewayIp
    override fun currentSubnet(): String? = subnet
    override fun currentSsid(): String? = ssid

    override suspend fun probeGatewayKey(): NetworkKey? {
        if (gatewayMac != null) return null
        probeCalls++
        return gatewayKey
    }

    override suspend fun snapshot(): NetworkSnapshot =
        (scriptedSnapshots.removeFirstOrNull() ?: super.snapshot()).also { snapshotsTaken += it }
}
