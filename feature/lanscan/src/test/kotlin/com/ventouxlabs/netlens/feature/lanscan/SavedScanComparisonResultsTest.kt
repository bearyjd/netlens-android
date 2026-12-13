package com.ventouxlabs.netlens.feature.lanscan

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Asserts what the comparison results actually show. Android hides other devices' MAC addresses from
 * apps, so a real scan rarely records one; these tests seed saved scans that do, which is the only
 * way to exercise the "Address changed" group short of a rooted or privileged device.
 */
@RunWith(RobolectricTestRunner::class)
class SavedScanComparisonResultsTest {
    @get:Rule
    val rule = createComposeRule()

    private fun scan(id: Long, capturedAt: Long, devicesJson: String) = LanScanInventoryEntry(
        id = id,
        name = "Scan $id",
        sourceEventId = id,
        capturedAt = capturedAt,
        subnet = "10.0.0.0/24",
        deviceCount = 1,
        devicesJson = devicesJson,
        networkKey = "l3:home",
        complete = true,
    )

    @Test
    fun universalMacAtTwoAddressesIsListedAsAddressChanged() {
        val earlier = scan(1, 100, """[{"ip":"10.0.0.5","macAddress":"00:11:22:33:44:55"}]""")
        val later = scan(2, 200, """[{"ip":"10.0.0.6","macAddress":"00:11:22:33:44:55"}]""")

        rule.setContent { SavedScanComparisonContent(SavedScanPair(earlier, later), confirmed = true) }

        rule.onNodeWithText(string(R.string.lanscan_compare_address_changed, 1)).assertIsDisplayed()
        rule.onNodeWithText(string(R.string.lanscan_compare_address_pair, "10.0.0.5", "10.0.0.6")).assertIsDisplayed()
    }

    @Test
    fun randomizedMacAtTwoAddressesIsNotListedAsAddressChanged() {
        // 0x02 in the first octet marks a locally administered (randomized) address: it does not
        // identify a device, so a move between addresses must stay unmatched instead of "changed".
        val earlier = scan(1, 100, """[{"ip":"10.0.0.5","macAddress":"02:11:22:33:44:55"}]""")
        val later = scan(2, 200, """[{"ip":"10.0.0.6","macAddress":"02:11:22:33:44:55"}]""")

        rule.setContent { SavedScanComparisonContent(SavedScanPair(earlier, later), confirmed = true) }

        // The results are showing, so the absence below is not just an unrendered screen.
        rule.onNodeWithText(string(R.string.lanscan_compare_caution)).assertIsDisplayed()
        rule.onNodeWithText(string(R.string.lanscan_compare_address_changed, 1)).assertDoesNotExist()
        rule.onNodeWithText(string(R.string.lanscan_compare_address_pair, "10.0.0.5", "10.0.0.6")).assertDoesNotExist()
    }

    private fun string(resource: Int, vararg args: Any): String =
        ApplicationProvider.getApplicationContext<Context>().getString(resource, *args)
}
