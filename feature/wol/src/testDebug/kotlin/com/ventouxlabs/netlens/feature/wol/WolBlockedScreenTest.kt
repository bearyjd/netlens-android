package com.ventouxlabs.netlens.feature.wol

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolHistoryDao
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolTargetDao
import com.ventouxlabs.netlens.feature.wol.engine.FakeWolSender
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.ventouxlabs.netlens.core.ui.R as CoreUiR

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class WolBlockedScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun aBlockedSendFromFarDownTheListShowsTheNoticeInView() {
        val sender = FakeWolSender()
        val targets = FakeWolTargetDao()
        runBlocking {
            repeat(9) {
                targets.insert(
                    WolTarget(label = "Saved $it", macAddress = "02:00:00:00:00:0$it", broadcastIp = "255.255.255.255", port = 9),
                )
            }
        }
        val viewModel = WolViewModel(
            sender, targets, FakeWolHistoryDao(), SavedStateHandle(), FakeLocalNetworkAccess(denied = true),
        )
        rule.setContent { WolScreen(viewModel = viewModel) }
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(8)

        rule.onAllNodesWithContentDescription(context.getString(R.string.wol_cd_send_magic_packet))[2].performClick()

        rule.onNodeWithText(context.getString(CoreUiR.string.local_network_blocked_title)).assertIsDisplayed()
        rule.runOnIdle { assertNull(sender.lastMac) }
    }
}
