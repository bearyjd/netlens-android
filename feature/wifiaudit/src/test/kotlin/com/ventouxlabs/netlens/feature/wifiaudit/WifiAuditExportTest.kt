package com.ventouxlabs.netlens.feature.wifiaudit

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
import com.ventouxlabs.netlens.feature.wifiaudit.engine.WifiAuditEngine
import com.ventouxlabs.netlens.feature.wifiaudit.model.ConnectedNetworkInfo
import com.ventouxlabs.netlens.feature.wifiaudit.model.WifiAuditUiState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WifiAuditExportTest {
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

    private val findings = WifiAuditEngine.audit(
        ConnectedNetworkInfo(
            ssid = "Home",
            bssid = "02:00:00:00:00:01",
            rssi = -45,
            frequency = 5180,
            security = "WEP",
            capabilities = "[WEP][WPS]",
            linkSpeedMbps = 300,
            ipAddress = "192.0.2.4",
        ),
    )
    private val state = WifiAuditUiState(ssid = "Home", findings = findings)

    @Test
    fun `copy takes the shown findings and counts the dismissed ones`() {
        show { WifiAuditExportActions(state.copy(dismissedIds = setOf("wps"))) }

        val lines = copied("Copy findings").lines()

        assertEquals(listOf("Wi-Fi Security Audit", "Network: Home", ""), lines.take(3))
        assertEquals(1, lines.count { it.startsWith("[Critical] ") })
        assertEquals(1, lines.count { it.startsWith("[Passed] ") })
        assertEquals(0, lines.count { it.startsWith("[Warning] ") })
        assertEquals("Dismissed and left out: 1", lines.last())
        rule.onAllNodesWithContentDescription("Share findings").assertCountEquals(0)
    }

    @Test
    fun `share is offered with Pro`() {
        show(isPro = true) { WifiAuditExportActions(state) }
        rule.onNodeWithContentDescription("Share findings").assertExists()
    }

    @Test
    fun `nothing is offered while an audit runs`() {
        show(isPro = true) { WifiAuditExportActions(state.copy(isAuditing = true)) }
        rule.onAllNodesWithContentDescription("Copy findings").assertCountEquals(0)
    }
}
