package com.ventouxlabs.netlens.core.scan.inventory

import com.ventouxlabs.netlens.core.scan.NewDeviceNotifier
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.scan.network.NetworkContext
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SnapshotNetworkKeyTest {
    private val fakes = InventoryFakes()
    private val repository = fakes.repository(
        object : NewDeviceNotifier {
            override fun createChannel() {}
            override fun notifyNew(devices: List<KnownDeviceEntity>) {}
        },
        autoMerge = false,
    )
    private val gatewayId = NetworkKey(NetworkKey.Kind.GATEWAY_ID, "upnp_udn:router")
    private val gatewayMac = NetworkKey(NetworkKey.Kind.GATEWAY_MAC, "aabbccddee00")
    private val weak = NetworkKey(NetworkKey.Kind.L3, "abc")

    @Test
    fun `the weak key is used only when there is no strong one`() = runTest {
        assertEquals("l3:abc", repository.snapshotNetworkKey(NetworkContext(listOf(weak))))
        assertEquals(gatewayMac.key, repository.snapshotNetworkKey(NetworkContext(listOf(gatewayMac, weak))))
        assertNull(repository.snapshotNetworkKey(NetworkContext.NONE))
    }

    @Test
    fun `strong keys that disagree give no key and do not fall back to the weak one`() = runTest {
        fakes.networkKeys.canonicalize(listOf(gatewayId), now = 1)

        assertNull(repository.snapshotNetworkKey(NetworkContext(listOf(gatewayMac, gatewayId, weak))))
    }
}
