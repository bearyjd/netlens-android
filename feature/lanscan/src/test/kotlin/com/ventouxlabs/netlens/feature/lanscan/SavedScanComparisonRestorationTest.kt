package com.ventouxlabs.netlens.feature.lanscan

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.model.LanScanInventoryEntry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavedScanComparisonRestorationTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun restoresSelectedScansWithoutReusingWeakNetworkConfirmation() {
        val restoration = StateRestorationTester(rule)
        val earlier = LanScanInventoryEntry(
            id = 1, name = "Earlier scan", sourceEventId = 1, capturedAt = 100,
            subnet = "192.168.1.0/24", deviceCount = 1,
            devicesJson = """[{"ip":"192.168.1.9"}]""", networkKey = "l3:example", complete = true,
        )
        val later = earlier.copy(id = 2, name = "Later scan", sourceEventId = 2, capturedAt = 200)
        restoration.setContent {
            SavedInventoriesTabContent(listOf(earlier, later), onCopy = {}, onShare = null, onDelete = {})
        }

        rule.onAllNodesWithText(text(R.string.lanscan_compare)).onFirst().performClick()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText(text(R.string.lanscan_compare_with)).assertIsDisplayed().performClick()

        val confirm = text(R.string.lanscan_compare_confirm)
        rule.onNodeWithText(confirm).assertIsDisplayed().performClick()
        rule.onNodeWithText(text(R.string.lanscan_compare_caution)).assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText(confirm).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.lanscan_compare_caution)).assertDoesNotExist()
    }

    @Test
    fun seeAllOpensTheTwoLatestCapturesAndDeletionRemovesTheSummary() {
        val first = LanScanInventoryEntry(
            id = 1, name = "First", sourceEventId = 1, capturedAt = 100,
            subnet = "192.0.2.0/24", deviceCount = 1, devicesJson = """[{"ip":"192.0.2.1"}]""",
            networkKey = "gw-mac:001122334455", complete = true,
        )
        val last = first.copy(id = 2, name = "Last", sourceEventId = 2, capturedAt = 200)
        val scans = androidx.compose.runtime.mutableStateOf(listOf(last, first))
        rule.setContent {
            SavedInventoriesTabContent(scans.value, onCopy = {}, onShare = null, onDelete = {})
        }
        val seeAll = text(R.string.lanscan_changes_see_all)
        rule.waitUntil(5_000) { rule.onAllNodesWithText(seeAll).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(seeAll).assertIsDisplayed().performClick()
        rule.onNodeWithText(text(R.string.lanscan_compare_caution)).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(text(R.string.lanscan_compare_close)).performClick()
        rule.runOnIdle { scans.value = listOf(last) }
        rule.onNodeWithText(seeAll).assertDoesNotExist()
    }

    private fun text(resource: Int): String = ApplicationProvider.getApplicationContext<Context>().getString(resource)
}
