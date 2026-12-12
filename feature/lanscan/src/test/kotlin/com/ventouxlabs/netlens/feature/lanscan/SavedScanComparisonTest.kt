package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import com.ventouxlabs.netlens.core.scan.model.ScanChange
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SavedScanComparisonTest {
    private val first = LanScanInventoryEntry(
        id = 1,
        name = "LAN scan",
        sourceEventId = 10,
        capturedAt = 100,
        subnet = "192.168.1.10/24",
        deviceCount = 1,
        devicesJson = """[{"ip":"192.168.1.20","macAddress":"00:11:22:33:44:55"}]""",
        networkKey = "l3:192.168.1.1/192.168.1.0/24",
        complete = true,
    )
    private val second = first.copy(
        id = 2,
        sourceEventId = 11,
        capturedAt = 200,
        subnet = "192.168.1.11/24",
        devicesJson = """[{"ip":"192.168.1.21","macAddress":"00:11:22:33:44:55"}]""",
    )

    @Test
    fun `host bits are normalized and a matching weak key requires confirmation`() {
        assertEquals(ComparisonEligibility.CONFIRM_NETWORK, comparisonEligibility(first, second))
        val strongKey = "gw-mac:001122334455"
        assertEquals(
            ComparisonEligibility.READY,
            comparisonEligibility(first.copy(networkKey = strongKey), second.copy(networkKey = strongKey)),
        )
    }

    @Test
    fun `missing key different key different subnet and duplicate snapshot are distinct`() {
        assertEquals(
            ComparisonEligibility.MISSING_NETWORK, comparisonEligibility(first, second.copy(networkKey = null)),
        )
        assertEquals(
            ComparisonEligibility.DIFFERENT_NETWORK, comparisonEligibility(first, second.copy(networkKey = "gw-mac:001122334455")),
        )
        assertEquals(
            ComparisonEligibility.DIFFERENT_NETWORK, comparisonEligibility(first, second.copy(subnet = "192.168.2.0/24")),
        )
        assertEquals(
            ComparisonEligibility.SAME_SCAN, comparisonEligibility(first, second.copy(sourceEventId = first.sourceEventId)),
        )
    }

    @Test
    fun `confirmation is required for a weak key and cannot override missing evidence`() {
        val weakPair = SavedScanPair(first, second)
        assertNull(weakPair.differences())
        assertEquals(
            ScanChange.ADDRESS_CHANGED,
            weakPair.differences(weakNetworkConfirmed = true)?.single()?.change,
        )
        assertNull(SavedScanPair(first, second.copy(networkKey = null)).differences(weakNetworkConfirmed = true))
        assertNull(
            SavedScanPair(first, second.copy(networkKey = "gw-mac:001122334455"))
                .differences(weakNetworkConfirmed = true),
        )
    }

    @Test
    fun `selection order does not determine scan order`() {
        val change = SavedScanPair(second, first).differences(weakNetworkConfirmed = true)?.single()
        assertEquals(ScanChange.ADDRESS_CHANGED, change?.change)
        assertEquals("192.168.1.20", change?.earlierIp)
        assertEquals("192.168.1.21", change?.laterIp)
    }

    @Test
    fun `damaged JSON is not treated as an empty scan`() {
        assertNull(SavedScanPair(first, second.copy(devicesJson = "broken")).differences(weakNetworkConfirmed = true))
        assertNull(SavedScanPair(first, second.copy(devicesJson = "[]")).differences(weakNetworkConfirmed = true))
    }
}
