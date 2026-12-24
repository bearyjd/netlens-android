package com.ventouxlabs.netlens.feature.wol

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolHistoryDao
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolTargetDao
import com.ventouxlabs.netlens.feature.wol.engine.FakeWolSender
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Opening Wake-on-LAN for one device: the MAC reaches the field in view, and only a tap sends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class WolScreenPrefillTest {
    @get:Rule
    val rule = createComposeRule()

    private val sender = FakeWolSender()
    private val targets = FakeWolTargetDao()

    private var mac by mutableStateOf<String?>(null)

    private fun render(initialMac: String?, savedTargets: Int = 0) {
        runBlocking {
            repeat(savedTargets) {
                targets.insert(
                    WolTarget(label = "Saved $it", macAddress = "02:00:00:00:00:0$it", broadcastIp = "255.255.255.255", port = 9),
                )
            }
        }
        val viewModel = WolViewModel(sender, targets, FakeWolHistoryDao(), SavedStateHandle(), FakeLocalNetworkAccess())
        mac = initialMac
        rule.setContent { WolScreen(initialMac = mac, viewModel = viewModel) }
    }

    @Test
    fun theMacFillsTheFieldAndWaitsForTheTap() {
        render(MAC)
        rule.onNode(hasSetTextAction() and hasText(MAC)).assertIsDisplayed()
        rule.runOnIdle { assertNull(sender.lastMac) }

        rule.onNodeWithText("Send Magic Packet").performClick()
        rule.runOnIdle { assertEquals(MAC, sender.lastMac) }
    }

    @Test
    fun theFilledFormIsInViewAboveAScreenfulOfSavedTargets() {
        render(MAC, savedTargets = 9)
        rule.onNode(hasSetTextAction() and hasText(MAC)).assertIsDisplayed()
        rule.onNodeWithText("Send Magic Packet").assertIsDisplayed()
    }

    @Test
    fun aMacArrivingWhileTheListIsScrolledBringsTheFormIntoView() {
        render(initialMac = null, savedTargets = 9)
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(4)

        rule.runOnIdle { mac = MAC }

        rule.onNode(hasSetTextAction() and hasText(MAC)).assertIsDisplayed()
        rule.onNodeWithText("Send Magic Packet").assertIsDisplayed()
        rule.runOnIdle { assertNull(sender.lastMac) }
    }

    @Test
    fun openedOnItsOwnTheSavedTargetsStillComeFirst() {
        render(initialMac = null, savedTargets = 9)
        rule.onNodeWithText("Saved 0").assertIsDisplayed()
        rule.onAllNodesWithText("Send Magic Packet").assertCountEquals(0)
    }

    private companion object {
        const val MAC = "AA:BB:CC:DD:EE:10"
    }
}
