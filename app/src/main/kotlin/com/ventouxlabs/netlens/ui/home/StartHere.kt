package com.ventouxlabs.netlens.ui.home

import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.navigation.ToolDestination

/** What Home knows about the default network. [Unknown] until it has been read. */
internal enum class HomeConnection { Unknown, Offline, Lan, OtherNetwork }

/**
 * [online] is null before the first reading. An online network whose interface could not be read is
 * also [HomeConnection.Unknown]. A VPN or cellular network is never a LAN.
 */
internal fun homeConnection(online: Boolean?, activeInterface: NetworkInterfaceInfo?): HomeConnection =
    when {
        online == null -> HomeConnection.Unknown
        !online -> HomeConnection.Offline
        activeInterface == null -> HomeConnection.Unknown
        activeInterface.isLan -> HomeConnection.Lan
        else -> HomeConnection.OtherNetwork
    }

/** The one tool Home suggests opening, or null for no row. [hasSavedLanScan] is null while unread. */
internal fun startHereTool(connection: HomeConnection, hasSavedLanScan: Boolean?): ToolDestination? =
    when (connection) {
        HomeConnection.Offline -> ToolDestination.Diagnosis
        HomeConnection.Lan -> ToolDestination.LanScan.takeIf { hasSavedLanScan == false }
        HomeConnection.Unknown, HomeConnection.OtherNetwork -> null
    }
