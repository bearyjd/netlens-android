package com.ventouxlabs.netlens.feature.lanscan

import app.cash.paparazzi.Paparazzi
import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import org.junit.Rule
import org.junit.Test

class SavedScanComparisonRenderTest {
    @get:Rule
    val paparazzi = Paparazzi()

    private val first = LanScanInventoryEntry(
        id = 1,
        name = "Earlier scan",
        sourceEventId = 1,
        capturedAt = 100,
        subnet = "10.0.0.2/24",
        deviceCount = 2,
        devicesJson = """[{"ip":"10.0.0.5","macAddress":"00:11:22:33:44:55"},{"ip":"10.0.0.8"}]""",
        networkKey = "l3:home",
        complete = true,
    )
    private val second = first.copy(
        id = 2,
        sourceEventId = 2,
        name = "Later scan",
        subnet = "10.0.0.3/24",
        capturedAt = 200,
        deviceCount = 1,
        devicesJson = """[{"ip":"10.0.0.6","macAddress":"00:11:22:33:44:55"}]""",
    )

    @Test
    fun `weak network confirmation composes before results are available`() {
        paparazzi.snapshot { SavedScanComparisonContent(SavedScanPair(first, second), confirmed = false) }
    }

    @Test
    fun `address change and uncertain group compose after confirmation`() {
        paparazzi.snapshot { SavedScanComparisonContent(SavedScanPair(first, second), confirmed = true) }
    }
}
