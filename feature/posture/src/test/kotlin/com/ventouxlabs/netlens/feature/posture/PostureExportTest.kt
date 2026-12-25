package com.ventouxlabs.netlens.feature.posture

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.billing.ProStatus
import com.ventouxlabs.netlens.core.network.VpnState
import com.ventouxlabs.netlens.feature.posture.engine.PostureScoreEngine
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PostureExportTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun show(isPro: Boolean = false, content: @Composable () -> Unit) = rule.setContent {
        val status = object : ProStatus {
            override val isPro = MutableStateFlow(isPro)
            override fun launchPurchase(activity: Activity) = Unit
        }
        CompositionLocalProvider(LocalProStatus provides status) { Row { content() } }
    }

    private fun copied(button: String): String {
        rule.onNodeWithContentDescription(button).performClick()
        val clipboard = rule.activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return clipboard.primaryClip!!.getItemAt(0).text.toString()
    }

    private val score = PostureScoreEngine.compute(
        encryptionType = "WPA2",
        isConnected = true,
        deviceCount = 3,
        vpnState = VpnState.None,
        untrustedNetwork = true,
    )

    @Test
    fun `copy takes the grade and every factor`() {
        show { PostureExportActions(score) }

        assertEquals(
            """
            Security Posture
            Grade C (69/100)
            Fair — some security gaps to address

            Wi-Fi Encryption: WPA2
              WPA2 is adequate but WPA3 is recommended

            Connected Devices: 3 devices
              3 devices — small, manageable network

            VPN Protection: Inactive
              No VPN on an untrusted network — your traffic may be visible to others
            """.trimIndent(),
            copied("Copy score"),
        )
        rule.onAllNodesWithContentDescription("Share score").assertCountEquals(0)
    }

    @Test
    fun `share is offered with Pro`() {
        show(isPro = true) { PostureExportActions(score) }
        rule.onNodeWithContentDescription("Share score").assertExists()
    }

    @Test
    fun `nothing is offered without a score`() {
        show(isPro = true) { PostureExportActions(null) }
        rule.onAllNodesWithContentDescription("Copy score").assertCountEquals(0)
    }
}
