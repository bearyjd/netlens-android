package com.ventouxlabs.netlens.feature.devices.model

import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.network.DisplayText

/**
 * What a watched network is called on screen: its name, else its subnet. Both can come from the
 * network (an SSID, a DHCP subnet), so both are flattened; the identity key is never shown.
 */
internal fun WatchedNetworkEntity.label(): String =
    DisplayText.flatten(displayName) ?: DisplayText.flatten(subnet).orEmpty()
