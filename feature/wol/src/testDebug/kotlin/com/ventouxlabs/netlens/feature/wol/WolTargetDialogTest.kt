package com.ventouxlabs.netlens.feature.wol

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolHistoryDao
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolTargetDao
import com.ventouxlabs.netlens.feature.wol.engine.FakeWolSender
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The add and edit dialog, laid out inline: a Robolectric Compose test never goes idle with a text
 * field in a dialog window. Fields, buttons and ViewModel wiring are the ones the dialog shows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class WolTargetDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val targets = FakeWolTargetDao()
    private lateinit var viewModel: WolViewModel

    @Before
    fun render() {
        runBlocking { targets.insert(SAVED) }
        viewModel = WolViewModel(FakeWolSender(), targets, FakeWolHistoryDao(), SavedStateHandle(), FakeLocalNetworkAccess())
        viewModel.onBroadcastIpChanged("10.0.0.255")
        viewModel.onPortChanged(4000)
        rule.setContent {
            val state by viewModel.state.collectAsState()
            if (state.showAddDialog) {
                TargetDialog(state, viewModel) { _, title, text, confirmButton, dismissButton ->
                    Column {
                        title()
                        text()
                        confirmButton()
                        dismissButton()
                    }
                }
            }
        }
    }

    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))

    private val address get() = field("Broadcast IP")
    private val port get() = field("Port")

    private fun SemanticsNodeInteraction.shown() =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    private fun stored(id: Long = 1) = runBlocking { targets.getById(id) }

    private fun openEdit() = rule.runOnUiThread { viewModel.editTarget(checkNotNull(stored())) }

    private fun openAdd() = rule.runOnUiThread { viewModel.showAddDialog() }

    @Test
    fun editShowsAndKeepsTheTargetsOwnValues() {
        openEdit()
        assertEquals("192.168.1.255", address.shown())
        assertEquals("7", port.shown())

        field("Label").performTextReplacement("Office router")
        rule.onNodeWithText("Update").performClick()

        rule.runOnIdle { assertEquals(SAVED.copy(id = 1, label = "Office router"), stored()) }
    }

    @Test
    fun aClearedPortTakesANewNumberAndBothFieldsAreSaved() {
        openEdit()
        address.performTextReplacement("172.16.0.255")
        port.performTextClearance()
        assertEquals("", port.shown())
        port.performTextInput("40000")
        rule.onNodeWithText("Update").performClick()

        rule.runOnIdle {
            assertEquals(SAVED.copy(id = 1, broadcastIp = "172.16.0.255", port = 40000), stored())
        }
    }

    @Test
    fun addShowsAndSavesTheQuickSendValues() {
        openAdd()
        assertEquals("10.0.0.255", address.shown())
        assertEquals("4000", port.shown())

        field("Label").performTextInput("NAS")
        field("MAC Address").performTextInput("112233445566")
        rule.onNodeWithText("Save").performClick()

        rule.runOnIdle {
            val added = checkNotNull(stored(2))
            assertEquals(
                WolTarget(2, "NAS", "11:22:33:44:55:66", "10.0.0.255", 4000, added.createdAt),
                added,
            )
        }
    }

    @Test
    fun aBadOrEmptyPortBlocksSavingAndSaysWhy() {
        openEdit()
        listOf("", "0", "65536").forEach {
            port.performTextReplacement(it)
            rule.onNodeWithText(PORT_ERROR, useUnmergedTree = true).assertExists()
            rule.onNodeWithText("Update").assertIsNotEnabled()
        }
        port.performTextReplacement("65535")
        rule.onNodeWithText(PORT_ERROR, useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("Update").assertIsEnabled()
    }

    @Test
    fun aBadAddressBlocksSavingAndSaysWhy() {
        openEdit()
        address.performTextReplacement("router.local")
        rule.onNodeWithText(ADDRESS_ERROR, useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Update").assertIsNotEnabled()
    }

    @Test
    fun cancelChangesNothing() {
        openEdit()
        address.performTextReplacement("172.16.0.255")
        port.performTextReplacement("9")
        rule.onNodeWithText("Cancel").performClick()

        rule.runOnIdle {
            assertEquals(SAVED.copy(id = 1), stored())
            assertEquals("10.0.0.255", viewModel.state.value.broadcastIp)
            assertEquals(4000, viewModel.state.value.port)
        }
    }

    private companion object {
        val SAVED = WolTarget(label = "Router", macAddress = "AA:BB:CC:DD:EE:FF", broadcastIp = "192.168.1.255", port = 7)
        const val PORT_ERROR = "Enter a port from 1 to 65535"
        const val ADDRESS_ERROR = "Enter an IPv4 address, such as 192.168.1.255"
    }
}
