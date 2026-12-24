package com.ventouxlabs.netlens.feature.devices

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.UserDetails
import com.ventouxlabs.netlens.core.data.model.userDetails
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.testing.FakeKeyValueStore
import com.ventouxlabs.netlens.core.data.testing.FakeKnownDeviceDao
import com.ventouxlabs.netlens.core.data.testing.FakeTransactionRunner
import com.ventouxlabs.netlens.core.scan.network.FakeNetworkIdentity
import com.ventouxlabs.netlens.core.scan.testing.InventoryFakes
import com.ventouxlabs.netlens.feature.devices.model.DeviceDetailsEdit
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Leaving the real screen for a tool and coming back, over a sheet that was showing a refused save's draft. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class DeviceSheetReturnTest {
    @get:Rule
    val rule = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val known = FakeKnownDeviceDao()
    private val viewModelStore = ViewModelStore()

    @After
    fun tearDown() = viewModelStore.clear()

    private fun nameField(value: String) = rule.onNode(hasSetTextAction() and hasText("Custom name") and hasText(value))

    @Test
    fun aDraftTheUserUndidDoesNotComeBack() {
        val viewModel = DevicesViewModel(
            knownDeviceDao = known,
            watchedNetworkDao = FakeWatchedNetworkDao(),
            networkIdentity = FakeNetworkIdentity(),
            userPreferences = UserPreferencesRepository(
                PreferenceDataStoreFactory.create { File(folder.root, "return.preferences_pb") },
                FakeKeyValueStore(),
            ),
            inventory = RecordingDeviceInventoryRepository(),
            watchScheduler = RecordingWatchScheduler(),
            networkKeys = InventoryFakes().networkKeys,
            defaultDispatcher = Dispatchers.Main.immediate,
            transactions = FakeTransactionRunner(),
            localNetworkAccess = FakeLocalNetworkAccess(),
        )
        viewModelStore.put("devices", viewModel)
        known.seed(
            KnownDeviceEntity(
                id = 7, macAddress = "aa:bb:cc:dd:ee:10", hostname = "nas", ip = "192.168.1.20", vendor = null,
                customName = "Stored", notes = "newer notes",
            ),
        )
        // The editor opened before the notes changed, so the save is refused and hands back a draft.
        val stale = UserDetails(customName = "Stored")
        viewModel.selectDevice(7)
        viewModel.saveDetails(7, stale, DeviceDetailsEdit.from(stale).copy(customName = "Typed", notes = "mine"))

        var onDevices by mutableStateOf(true)
        rule.setContent {
            if (onDevices) {
                DevicesScreen(onNavigateToTool = { _, _ -> onDevices = false }, viewModel = viewModel)
            }
        }
        rule.runOnIdle { assertNotNull(viewModel.uiState.value.detailDraft) }
        rule.onNodeWithText("Check ports").assertIsNotEnabled()

        nameField("Typed").performScrollTo().performTextReplacement("Stored")
        rule.onNodeWithText("Check ports").performScrollTo().performClick()
        rule.onNodeWithText("Check ports").assertDoesNotExist()
        rule.runOnIdle { onDevices = true }

        nameField("Stored").assertExists()
        // The only record left of the text the refused save did not apply.
        rule.onNodeWithText("You typed:", substring = true).assertTextContains("mine", substring = true)
        rule.onNodeWithText("Check ports").assertIsEnabled()
        assertEquals(UserDetails(customName = "Stored", notes = "newer notes"), known.byId(7)?.userDetails())
    }
}
