package com.ventouxlabs.netlens.ui.home

import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.navigation.ToolDestination
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StartHereTest {

    private fun iface(isLan: Boolean) =
        NetworkInterfaceInfo("192.0.2.2", 24, "if0", "label", isVpn = false, isLan = isLan)

    @Test
    fun `connection is read from the online flag and the active interface`() {
        val table = listOf(
            Triple(null, null, HomeConnection.Unknown),
            Triple(null, iface(isLan = true), HomeConnection.Unknown),
            Triple(false, null, HomeConnection.Offline),
            Triple(false, iface(isLan = true), HomeConnection.Offline),
            Triple(true, null, HomeConnection.Unknown),
            Triple(true, iface(isLan = true), HomeConnection.Lan),
            Triple(true, iface(isLan = false), HomeConnection.OtherNetwork),
        )
        table.forEach { (online, active, expected) ->
            assertEquals(expected, homeConnection(online, active), "online=$online active=$active")
        }
    }

    @Test
    fun `only offline and an unscanned LAN suggest a tool`() {
        val table = listOf(
            Triple(HomeConnection.Unknown, null, null),
            Triple(HomeConnection.Unknown, false, null),
            Triple(HomeConnection.Unknown, true, null),
            Triple(HomeConnection.Offline, null, ToolDestination.Diagnosis),
            Triple(HomeConnection.Offline, false, ToolDestination.Diagnosis),
            Triple(HomeConnection.Offline, true, ToolDestination.Diagnosis),
            Triple(HomeConnection.Lan, null, null),
            Triple(HomeConnection.Lan, false, ToolDestination.LanScan),
            Triple(HomeConnection.Lan, true, null),
            Triple(HomeConnection.OtherNetwork, null, null),
            Triple(HomeConnection.OtherNetwork, false, null),
            Triple(HomeConnection.OtherNetwork, true, null),
        )
        table.forEach { (connection, scanned, expected) ->
            assertEquals(expected, startHereTool(connection, scanned), "$connection scanned=$scanned")
        }
    }
}
