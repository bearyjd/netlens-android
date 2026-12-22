package com.ventouxlabs.netlens.feature.devices

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.feature.devices.model.DevicesUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The detail sheet's "Check ports" and "Wake" actions, driven through the whole Devices screen body. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class DeviceActionsTest {
    @get:Rule
    val rule = createComposeRule()

    private val opened = mutableListOf<Pair<String, String>>()
    private val written = mutableListOf<String>()

    private fun render(mac: String?, saving: Boolean = false) {
        val device = KnownDeviceEntity(
            id = 7,
            macAddress = mac,
            hostname = "nas",
            ip = "192.168.1.20",
            vendor = null,
            customName = "Backup box",
        )
        rule.setContent {
            DevicesContent(
                state = DevicesUiState(selectedDeviceId = 7, selectedDevice = device, detailSaving = saving),
                isPro = true,
                onBack = {},
                onCopyResults = {},
                onShareResults = {},
                watchSection = {},
                onAutoMergeToggle = {},
                onOpenSuggestions = {},
                onCloseSuggestions = {},
                onMergeSuggestion = { _, _, _ -> },
                onRejectSuggestion = {},
                onSearchQueryChanged = {},
                onToggleTag = {},
                onClearTags = {},
                onSelectDevice = {},
                onSaveDetails = { _, _, _ -> written += "save" },
                onToggleKnown = { written += "known" },
                onDelete = { written += "delete" },
                onNavigateToTool = { route, query -> opened += route to query },
            )
        }
    }

    private fun typeName(name: String) =
        rule.onNode(hasSetTextAction() and hasText("Custom name")).performScrollTo().performTextReplacement(name)

    @Test
    fun theActionsOpenTheirToolsFilledInAndWriteNothing() {
        render(mac = "aa:bb:cc:dd:ee:10")
        rule.onNodeWithText("Check ports").performScrollTo().performClick()
        rule.onNodeWithText("Wake").performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(listOf("portscan" to "192.168.1.20", "wol" to "AA:BB:CC:DD:EE:10"), opened)
            assertEquals(emptyList<String>(), written)
        }
    }

    @Test
    fun wakeIsHiddenWithoutAStoredMac() {
        render(mac = null)
        rule.onNodeWithText("Check ports").assertExists()
        rule.onNodeWithText("Wake").assertDoesNotExist()
    }

    @Test
    fun unsavedEditsHoldTheActionsUntilTheyAreUndone() {
        render(mac = "aa:bb:cc:dd:ee:10")
        typeName("Garage NAS")
        rule.onNodeWithText("Check ports").assertIsNotEnabled()
        rule.onNodeWithText("Wake").assertIsNotEnabled()
        rule.onNodeWithText("Save or undo your changes to use these.").assertExists()

        typeName("Backup box")
        rule.onNodeWithText("Check ports").assertIsEnabled()
        rule.onNodeWithText("Wake").assertIsEnabled()
        rule.runOnIdle { assertEquals(emptyList<String>(), written) }
    }

    @Test
    fun anUnsavedEditInAnyFieldHoldsTheActions() {
        render(mac = "aa:bb:cc:dd:ee:10")
        for (label in listOf("Device type", "Operating system", "Model", "Location", "Tags", "Notes")) {
            val field = rule.onNode(hasSetTextAction() and hasText(label))
            field.performScrollTo().performTextReplacement("x")
            rule.onNodeWithText("Check ports").assertIsNotEnabled()
            rule.onNodeWithText("Wake").assertIsNotEnabled()

            field.performTextReplacement("")
            rule.onNodeWithText("Check ports").assertIsEnabled()
        }
    }

    @Test
    fun aSaveInFlightHoldsTheActions() {
        render(mac = "aa:bb:cc:dd:ee:10", saving = true)
        rule.onNodeWithText("Check ports").assertIsNotEnabled()
        // Nothing was typed here, so there is nothing to save or undo.
        rule.onNodeWithText("Save or undo your changes to use these.").assertDoesNotExist()
    }

    @Test
    fun theFirstTypedCharacterDoesNotMoveTheFields() {
        render(mac = "aa:bb:cc:dd:ee:10")
        val gap = {
            val action = rule.onNodeWithText("Check ports").getUnclippedBoundsInRoot()
            val field = rule.onNode(hasSetTextAction() and hasText("Custom name")).getUnclippedBoundsInRoot()
            field.top - action.top
        }
        val before = gap()
        typeName("Garage NAS")
        rule.onNodeWithText("Save or undo your changes to use these.").assertExists()
        assertEquals(before, gap())
    }
}
