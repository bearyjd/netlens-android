package com.ventouxlabs.netlens.feature.monitor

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
import com.ventouxlabs.netlens.core.data.model.EndpointCheck
import com.ventouxlabs.netlens.core.data.model.MonitoredEndpoint
import com.ventouxlabs.netlens.feature.monitor.model.MonitorUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MonitorExportTest {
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

    private val api = MonitoredEndpoint(id = 1, label = "API", url = "https://me:secret@example.com:8443/health?token=abc#x")
    private val site = MonitoredEndpoint(id = 2, label = "Site\nForged", url = "https://example.org")
    private val ok = EndpointCheck(id = 1, endpointId = 1, timestamp = 1_000, statusCode = 200, latencyMs = 120, isSuccess = true)
    private val timeout = EndpointCheck(
        id = 2,
        endpointId = 1,
        timestamp = 61_000,
        statusCode = 0,
        latencyMs = 10_000,
        isSuccess = false,
        errorMessage = "Request timeout has expired [url=https://example.com/health?token=abc]",
    )

    private fun time(at: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(at))

    @Test
    fun `copying the list takes every endpoint with its latest check and no secrets`() {
        show {
            MonitorExportActions(MonitorUiState(endpoints = listOf(api, site), latestChecksByEndpointId = mapOf(1L to ok)))
        }

        assertEquals(
            """
            Endpoint Monitor

            API — https://example.com:8443/health?…
              ${time(1_000)} · Up · HTTP 200 · 120 ms

            Site Forged — https://example.org
              No data
            """.trimIndent(),
            copied("Copy checks"),
        )
        rule.onAllNodesWithContentDescription("Share checks").assertCountEquals(0)
    }

    @Test
    fun `copying an open endpoint takes its checks without the error text`() {
        show(isPro = true) {
            MonitorExportActions(MonitorUiState(endpoints = listOf(api), selectedEndpoint = api, checks = listOf(timeout, ok)))
        }

        assertEquals(
            """
            API — https://example.com:8443/health?…
            Slow above 1000 ms
            Latest checks, newest first (2):
              ${time(61_000)} · Down · no response · 10000 ms
              ${time(1_000)} · Up · HTTP 200 · 120 ms
            """.trimIndent(),
            copied("Copy checks"),
        )
        rule.onNodeWithContentDescription("Share checks").assertExists()
    }

    @Test
    fun `nothing is offered before the first check`() {
        show(isPro = true) { MonitorExportActions(MonitorUiState(endpoints = listOf(api))) }
        rule.onAllNodesWithContentDescription("Copy checks").assertCountEquals(0)
    }

    @Test
    fun `an address that cannot be read safely is left out`() {
        assertEquals("", shareableUrl("https://a@b@example.com/"))
        assertEquals("", shareableUrl("not an address"))
    }
}
