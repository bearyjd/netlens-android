package com.ventouxlabs.netlens.feature.lanscan

import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SavedScanSummaryTest {
    private val older = LanScanInventoryEntry(
        id = 1, name = "A", sourceEventId = 10, capturedAt = 100, subnet = "192.0.2.0/24",
        networkKey = "gw-mac:001122334455", complete = true, deviceCount = 1,
        devicesJson = """[{"ip":"192.0.2.1","macAddress":"00:11:22:33:44:66"}]""",
    )
    private val newer = older.copy(
        id = 2, sourceEventId = 11, capturedAt = 200, name = "B",
        devicesJson = """[{"ip":"192.0.2.2","macAddress":"00:11:22:33:44:66"}]""",
    )

    @Test
    fun `capture time wins over save order and duplicate events`() {
        val copy = newer.copy(id = 3)
        val old = older.copy(id = 4, capturedAt = 50, sourceEventId = 1, createdAt = Long.MAX_VALUE)
        assertEquals(SavedScanSummary(1, 3, 1, 0), latestSavedSummary(listOf(old, newer, older, copy)))
        assertNull(latestSavedSummary(listOf(copy, newer)))
        assertNull(latestSavedSummary(emptyList()))
    }

    @Test
    fun `no automatic comparison for unverified networks or unreadable scans`() {
        listOf(null, "l3:home", "gw-mac:broken", "gw-id:").forEach { key ->
            assertNull(latestSavedSummary(listOf(older.copy(networkKey = key), newer.copy(networkKey = key))))
        }
        listOf(
            newer.copy(networkKey = "gw-mac:001122334456"),
            newer.copy(subnet = "192.0.2.0/25"),
            newer.copy(complete = false),
            newer.copy(complete = null),
            newer.copy(devicesJson = "broken"),
            newer.copy(deviceCount = 2),
        ).forEach { invalid ->
            assertNull(latestSavedSummary(listOf(older, invalid)))
        }
        assertNull(latestSavedSummary(listOf(older.copy(complete = false), newer)))
    }

    @Test
    fun `only definite differences count and uncertainty stays visible`() {
        val partial = newer.copy(
            devicesJson = """[{"ip":"192.0.2.2","macAddress":"02:11:22:33:44:66"}]""",
        )
        assertEquals(SavedScanSummary(1, 2, 1, 1), latestSavedSummary(listOf(older, partial)))
        assertEquals(SavedScanSummary(1, 2, 0, 0), latestSavedSummary(listOf(older, newer.copy(devicesJson = older.devicesJson))))
        assertEquals(SavedScanSummary(1, 2, 0, 2), latestSavedSummary(listOf(
            older.copy(devicesJson = """[{"ip":"192.0.2.1"}]"""), partial,
        )))
    }
}
