package com.ventouxlabs.netlens.feature.ping

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.ventouxlabs.netlens.feature.ping.model.PingUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The notice is taller than a small screen allows, and public targets still have to be started below it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PingBlockedNoticeLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    private var state by mutableStateOf(PingUiState(host = "192.168.1.1"))
    private val started = mutableListOf<String>()
    private var rechecks = 0

    private fun render(fontScale: Float) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
            PingContent(
                state = state,
                onHostChange = {},
                onModeChanged = {},
                onCountChanged = {},
                onStartPing = { host, _ -> started += host },
                onStopPing = {},
                onPausePing = {},
                onResumePing = {},
                onCopyResults = {},
                onRecheckLocalNetwork = { rechecks++ },
            )
        }
    }

    private fun aPublicRunCanBeStartedAfterABlockedOne(fontScale: Float) {
        render(fontScale)
        state = state.copy(localNetworkBlocked = true)
        rule.onNodeWithText(NOTICE).assertIsDisplayed()
        assertTrue(rechecks > 0)

        state = state.copy(host = "8.8.8.8")
        rule.onNodeWithText("Ping").performScrollTo().assertIsDisplayed().performClick()

        rule.waitForIdle()
        assertEquals(listOf("8.8.8.8"), started)
        // That run was refused too: the notice comes back into view.
        rule.onNodeWithText(NOTICE).assertIsDisplayed()

        state = state.copy(localNetworkBlocked = false)
        rule.onNodeWithText(NOTICE).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w640dp-h296dp-land")
    fun theStartButtonIsWithinReachInLandscape() = aPublicRunCanBeStartedAfterABlockedOne(1f)

    @Test
    @Config(qualifiers = "w360dp-h576dp-port")
    fun theStartButtonIsWithinReachWithLargeText() = aPublicRunCanBeStartedAfterABlockedOne(2f)

    @Test
    @Config(qualifiers = "w640dp-h296dp-land")
    fun aNewNoticeIsInViewHoweverFarTheLastOneWasScrolled() {
        render(2f)
        state = state.copy(localNetworkBlocked = true)
        rule.onNodeWithText("Ping").performScrollTo()
        rule.onNodeWithText(NOTICE).assertIsNotDisplayed()

        state = state.copy(localNetworkBlocked = false)
        rule.waitForIdle()
        state = state.copy(localNetworkBlocked = true)

        rule.onNodeWithText(NOTICE).assertIsDisplayed()
    }

    private companion object {
        const val NOTICE = "Local network access is off"
    }
}
