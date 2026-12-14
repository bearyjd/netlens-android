package com.ventouxlabs.netlens.feature.wifi

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionSummary
import com.ventouxlabs.netlens.core.data.model.WifiSurveyPointEntity
import com.ventouxlabs.netlens.feature.wifi.model.ConnectedWifiInfo
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.WifiSignalSample
import com.ventouxlabs.netlens.feature.wifi.model.WifiSurveyUiState
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1600dp")
class HostileSsidScreenTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun networkListAndConnectedCardFlattenSsids() {
        val networks = listOf(
            WifiNetwork("two\nrows", "aa:bb:cc:dd:ee:01", 2437, 6, 20, -45, "WPA2", ""),
            WifiNetwork("\u200B", "aa:bb:cc:dd:ee:02", 2462, 11, 20, -60, "Open", ""),
        )
        val state = WifiUiState(
            networks = networks,
            connectedInfo = ConnectedWifiInfo("home\u202Enet", "aa:bb:cc:dd:ee:03", 144, 2437, -45, null),
        )
        rule.setContent {
            WifiContent(state, networks, onBandSelected = { _: WifiBand -> }, isPro = false, onRetry = {})
        }

        rule.onNodeWithText("homenet").assertIsDisplayed()
        rule.onNodeWithText("two rows").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.wifi_hidden_ssid)).assertIsDisplayed()
    }

    @Test
    fun surveyFlattensLiveSsidAndSessionNames() {
        val state = WifiSurveyUiState(
            isSurveying = true,
            activeSessionId = 1,
            viewedSessionId = 1,
            viewedSessionName = "home\nnet",
            liveSample = WifiSignalSample(1_000L, -50, "live\u202Enet", null, 2437, 144),
            points = listOf(WifiSurveyPointEntity(1, 1, "Kitchen", 1_000L, -50, -52, -48, 8, null, 2437, 6, 144)),
            sessions = listOf(
                WifiSurveySessionSummary(1, "old\r\nwalk", null, 1_000L, 2_000L, 1, -50, -50),
                WifiSurveySessionSummary(2, "\u200B", null, 1_000L, 2_000L, 1, -50, -50),
            ),
        )
        rule.setContent {
            WifiSurveyTab(state, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }

        rule.onNodeWithText("livenet").assertIsDisplayed()
        rule.onAllNodesWithText("home net")[0].assertIsDisplayed()
        rule.onNodeWithText("old walk").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.wifi_survey_compare_unnamed)).assertIsDisplayed()
    }

    private fun text(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
}
