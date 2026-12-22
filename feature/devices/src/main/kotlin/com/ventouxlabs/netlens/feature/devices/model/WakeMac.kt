package com.ventouxlabs.netlens.feature.devices.model

import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.scan.model.identity.MacAddresses

/** The stored MAC as `AA:BB:CC:DD:EE:FF`, or null when no single network card can hold it. */
internal fun KnownDeviceEntity.wakeMac(): String? =
    MacAddresses.normalize(macAddress)
        ?.takeUnless(MacAddresses::isMulticast)
        ?.uppercase()
        ?.chunked(2)
        ?.joinToString(":")
