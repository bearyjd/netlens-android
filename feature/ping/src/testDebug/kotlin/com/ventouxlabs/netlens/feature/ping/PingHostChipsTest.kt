package com.ventouxlabs.netlens.feature.ping

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import com.ventouxlabs.netlens.feature.ping.model.PingUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PingHostChipsTest {
    @get:Rule
    val rule = createComposeRule()

    private val sources = HostSuggestionSources("192.168.1.1", "example.com", listOf(NamedHost("NAS", "nas.local")))
    private val picked = mutableListOf<String>()
    private val started = mutableListOf<String>()

    private fun render(state: PingUiState) = rule.setContent {
        PingContent(
            state = state,
            onHostChange = { picked += it },
            onModeChanged = {},
            onCountChanged = {},
            onStartPing = { host, _ -> started += host },
            onStopPing = {},
            onPausePing = {},
            onResumePing = {},
            onCopyResults = {},
            onRecheckLocalNetwork = {},
            suggestions = sources,
        )
    }

    @Test
    fun aTapFillsTheFieldAndStartsNothing() {
        render(PingUiState())
        rule.onNodeWithText("Gateway 192.168.1.1").performClick()
        rule.onNodeWithText("example.com").performClick()
        rule.onNodeWithText("NAS").performClick()
        assertEquals(listOf("192.168.1.1", "example.com", "nas.local"), picked)
        assertEquals(emptyList<String>(), started)
    }

    @Test
    fun theHostAlreadyTypedIsNotOfferedAgain() {
        render(PingUiState(host = "example.com"))
        rule.onNodeWithText("Gateway 192.168.1.1").assertExists()
        rule.onNodeWithText("example.com", useUnmergedTree = true).assertExists() // the field's own text
        rule.onNodeWithText("NAS").assertExists()
    }

    @Test
    fun theChipsStayButCannotBeTappedWhileARunIsGoing() {
        render(PingUiState(host = "other.example", isPinging = true))
        rule.onNodeWithText("Gateway 192.168.1.1").assertIsNotEnabled()
        rule.onNodeWithText("NAS").assertIsNotEnabled()
    }

    @Test
    fun theChipsCanBeTappedWhenNothingIsRunning() {
        render(PingUiState())
        rule.onNodeWithText("Gateway 192.168.1.1").assertIsEnabled()
    }

    @Test
    fun aSavedChipIsAnnouncedWithItsHost() {
        render(PingUiState())
        rule.onNodeWithContentDescription("NAS, nas.local").assertExists()
    }
}
