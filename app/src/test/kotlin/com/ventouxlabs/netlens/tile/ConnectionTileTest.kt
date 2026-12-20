package com.ventouxlabs.netlens.tile

import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConnectionTileTest {
    @Test
    fun `portal and unconfirmed take priority over VPN and only validated connections are active`() {
        val connected = DefaultNetworkEvidence.Reported(emptySet(), false, true, false)
        assertEquals(ConnectionSummary(R.string.tile_online, true), connectionSummary(connected))
        val vpn = connected.copy(usesVpn = true)
        assertEquals(ConnectionSummary(R.string.tile_vpn, true), connectionSummary(vpn))
        assertEquals(ConnectionSummary(R.string.tile_unconfirmed), connectionSummary(vpn.copy(internetValidated = false)))
        assertEquals(ConnectionSummary(R.string.tile_portal), connectionSummary(vpn.copy(captivePortalDetected = true)))
        assertEquals(ConnectionSummary(R.string.tile_offline), connectionSummary(DefaultNetworkEvidence.NoDefaultNetwork))
        assertEquals(ConnectionSummary(R.string.tile_changed), connectionSummary(DefaultNetworkEvidence.NetworkChanged))
        assertEquals(ConnectionSummary(R.string.tile_unavailable), connectionSummary(DefaultNetworkEvidence.Unavailable))
    }
}
