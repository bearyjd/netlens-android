package com.ventouxlabs.netlens.feature.traceroute

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TracerouteHostChipsTest {
    @get:Rule
    val rule = createComposeRule()

    private val sources = HostSuggestionSources("192.168.1.1", "example.com", listOf(NamedHost("NAS", "nas.local")))
    private val picked = mutableListOf<String>()
    private val versions = mutableListOf<IpVersion>()
    private val started = mutableListOf<String>()

    private fun render(state: TracerouteUiState) = rule.setContent {
        TracerouteContent(
            state = state,
            onHostChange = { picked += it },
            onStartTrace = { started += it },
            onStopTrace = {},
            onNavigateToTool = { _, _ -> },
            onRecheckLocalNetwork = {},
            suggestions = sources,
            onIpVersionChange = { versions += it },
        )
    }

    @Test
    fun aTapFillsTheFieldAndStartsNothing() {
        render(TracerouteUiState())
        rule.onNodeWithText("Gateway 192.168.1.1").performClick()
        rule.onNodeWithText("example.com").performClick()
        rule.onNodeWithText("NAS").performClick()
        assertEquals(listOf("192.168.1.1", "example.com", "nas.local"), picked)
        assertEquals(emptyList<String>(), started)
    }

    @Test
    fun theHostAlreadyTypedIsNotOfferedAgain() {
        render(TracerouteUiState(host = "nas.local"))
        rule.onNodeWithText("Gateway 192.168.1.1").assertExists()
        rule.onNodeWithText("example.com").assertExists()
        rule.onNodeWithText("NAS").assertDoesNotExist()
    }

    @Test
    fun theChipsStayButCannotBeTappedWhileATraceIsGoing() {
        render(TracerouteUiState(host = "x.example", isTracing = true, isBusy = true))
        rule.onNodeWithText("Gateway 192.168.1.1").assertIsNotEnabled()
        rule.onNodeWithText("NAS").assertIsNotEnabled()
    }

    @Test
    fun theChipsStayButCannotBeTappedWhileFinishingUpAfterTheTrace() {
        render(TracerouteUiState(host = "x.example", isBusy = true))
        rule.onNodeWithText("NAS").assertIsNotEnabled()
    }

    @Test
    fun theChipsStayButCannotBeTappedWhileHopsAreMeasured() {
        render(TracerouteUiState(host = "x.example", isMeasuring = true))
        rule.onNodeWithText("Gateway 192.168.1.1").assertIsNotEnabled()
        rule.onNodeWithText("NAS").assertIsNotEnabled()
        rule.onNodeWithText("NAS").performClick()
        assertEquals(emptyList<String>(), picked)
    }

    @Test
    fun theChipsCanBeTappedWhenNothingIsRunning() {
        render(TracerouteUiState())
        rule.onNodeWithText("Gateway 192.168.1.1").assertIsEnabled()
    }

    @Test
    fun aSavedChipIsAnnouncedWithItsHost() {
        render(TracerouteUiState())
        rule.onNodeWithContentDescription("NAS, nas.local").assertExists()
    }

    @Test
    fun theIpVersionCanBeChosenForANameButNotForAnAddress() {
        render(TracerouteUiState(host = "x.example"))
        rule.onNodeWithText("IPv6").performClick()
        assertEquals(listOf(IpVersion.IPV6), versions)
    }

    @Test
    fun anAddressLeavesNoIpVersionToChoose() {
        render(TracerouteUiState(host = "2001:db8::1"))
        rule.onNodeWithText("IPv6").assertIsNotEnabled()
        rule.onNodeWithText("Automatic").assertIsNotEnabled()
    }
}
