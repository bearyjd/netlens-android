package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.identity.DeviceIdentifier
import com.ventouxlabs.netlens.core.scan.model.identity.IdentifierKind
import com.ventouxlabs.netlens.core.scan.model.identity.ObservationSource
import com.ventouxlabs.netlens.feature.lanscan.model.ScanSnapshotDevice
import com.ventouxlabs.netlens.feature.lanscan.model.ScanSnapshotIdentifier
import com.ventouxlabs.netlens.feature.lanscan.model.toSnapshotDevice
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ScanSnapshotIdentifiersTest {

    private fun udn(value: String) = DeviceIdentifier(IdentifierKind.UPNP_UDN, value, ObservationSource.SSDP)

    @Test
    fun `a snapshot keeps sanitised identifiers through storage`() {
        val device = LanDevice(ip = "10.0.0.2", identifiers = setOf(udn("uuid:abc"), udn("uuid:bad\nrow")))

        val stored = Json.encodeToString(device.toSnapshotDevice())

        assertEquals(
            listOf(ScanSnapshotIdentifier("UPNP_UDN", "uuid:abc")),
            Json.decodeFromString<ScanSnapshotDevice>(stored).identifiers,
        )
    }
}
