package com.ventouxlabs.netlens.feature.wifi

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.feature.wifi.model.RefreshStatus
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")
class ChannelRatingScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val network = WifiNetwork("Home", "aa:bb:cc:dd:ee:01", 5180, 36, 40, -45, "WPA2", "")
    private val fresh = WifiUiState(
        networks = listOf(network),
        refreshStatus = RefreshStatus.SUCCEEDED,
        selectedBand = WifiBand.FIVE_GHZ,
        capturedAtMs = System.currentTimeMillis() - 120_000,
    )

    @Test
    fun ratingShowsChannelsAgeAndLimits() {
        show(fresh)

        rule.onNodeWithText("Channel crowding, 5 GHz").assertIsDisplayed()
        rule.onNodeWithContentDescription("Channel 36: light crowding, 1 network").assertIsDisplayed()
        rule.onNodeWithContentDescription("Channel 40: light crowding, 1 network").assertIsDisplayed()
        rule.onNodeWithText("44–64, 100–144, 149–165", substring = true).assertIsDisplayed()
        rule.onNodeWithText(text(R.string.wifi_rating_limits)).assertIsDisplayed()
        // Once in the screen status and once beside the rating.
        rule.onAllNodesWithText("(2m ago)", substring = true).assertCountEquals(2)
        rule.onAllNodesWithText(text(R.string.wifi_rating_earlier)).assertCountEquals(0)
    }

    @Test
    fun ratingFollowsANewScanOnTheSameBand() {
        var state by mutableStateOf(fresh)
        rule.setContent {
            WifiContent(state, state.networks, onBandSelected = {}, isPro = true, onRetry = {})
        }
        rule.onNodeWithContentDescription("Channel 36: light crowding, 1 network").assertIsDisplayed()

        val moved = network.copy(frequency = 5745, channelNumber = 149, channelWidth = 20)
        rule.runOnIdle { state = fresh.copy(networks = listOf(moved)) }

        rule.onNodeWithContentDescription("Channel 149: light crowding, 1 network").assertIsDisplayed()
        rule.onAllNodesWithContentDescription("Channel 36", substring = true).assertCountEquals(0)
    }

    @Test
    fun ratingDuringARefreshSaysItIsEarlier() {
        show(fresh.copy(refreshStatus = RefreshStatus.RUNNING))

        rule.onNodeWithText(text(R.string.wifi_rating_earlier)).assertIsDisplayed()
    }

    @Test
    fun ratingFromAFailedRefreshSaysItIsEarlier() {
        show(fresh.copy(refreshStatus = RefreshStatus.FAILED))

        rule.onNodeWithText(text(R.string.wifi_rating_earlier)).assertIsDisplayed()
    }

    @Test
    fun networkWithAnUnknownWidthIsDisclosed() {
        show(fresh.copy(networks = listOf(network.copy(channelWidth = 0))))

        rule.onNodeWithText("1 network did not report its full channel range", substring = true).assertIsDisplayed()
    }

    @Test
    fun allBandsAsksForABandInsteadOfRating() {
        show(fresh.copy(selectedBand = WifiBand.ALL))

        rule.onNodeWithText(text(R.string.wifi_rating_pick_band)).assertIsDisplayed()
        assertNoRating()
    }

    @Test
    fun emptyScanHasNoRating() {
        show(fresh.copy(networks = emptyList(), capturedAtMs = null))

        assertNoRating()
    }

    @Test
    fun ratingFollowsTheChannelGraphProGate() {
        show(fresh, isPro = false)

        assertNoRating()
    }

    private fun assertNoRating() {
        rule.onAllNodesWithText("Channel crowding", substring = true).assertCountEquals(0)
    }

    private fun show(state: WifiUiState, isPro: Boolean = true) {
        rule.setContent {
            WifiContent(state, state.networks, onBandSelected = {}, isPro = isPro, onRetry = {})
        }
    }

    private fun text(id: Int): String = ApplicationProvider.getApplicationContext<Context>().getString(id)
}
