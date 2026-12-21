package com.ventouxlabs.netlens.feature.wifi

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionEntity
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionSummary
import com.ventouxlabs.netlens.feature.wifi.engine.ComparedSpot
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyApComparison
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyComparison
import com.ventouxlabs.netlens.feature.wifi.model.WifiSurveyUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SurveyComparisonRestorationTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun restoresSelectedSurveysAndReloadsTheirResults() {
        val restoration = StateRestorationTester(rule)
        val earlier = WifiSurveySessionEntity(id = 1, name = "Earlier walk", ssid = null, startedAt = 10, endedAt = 20)
        val later = earlier.copy(id = 2, name = "Later walk", startedAt = 30, endedAt = 40)
        val result = SurveyComparison(
            earlier, later, listOf(ComparedSpot("Landing", -75, -65, SurveyApComparison.SAME)),
            ambiguousNames = 0, unmatchedNames = 0,
        )
        val requests = mutableListOf<Pair<Long, Long>>()
        restoration.setContent {
            WifiSurveyTab(
                state = WifiSurveyUiState(sessions = listOf(summary(earlier), summary(later))),
                onStartSurvey = {}, onStopSurvey = {}, onLabelChanged = {}, onCapturePoint = {}, onCancelCapture = {},
                onDeletePoint = {}, onSelectSession = {}, onDeleteSession = {}, onToggleSort = {},
                onCompareSurveys = { first, second ->
                    requests.add(first to second)
                    result
                },
            )
        }

        val compareTitle = text(R.string.wifi_survey_compare_title)
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
            .performScrollToNode(hasText(compareTitle))
        rule.onNodeWithText(compareTitle).performClick()
        rule.onNodeWithText("\u2068Earlier walk\u2069 ·", substring = true).performClick()
        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Choose a survey to compare with \u2068Earlier walk\u2069", substring = true).assertIsDisplayed()
        rule.onNodeWithText("\u2068Later walk\u2069 ·", substring = true).performClick()
        rule.onNodeWithText("Landing").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Landing").assertIsDisplayed()
        rule.onNodeWithText(text(R.string.wifi_export_preview)).performClick()
        rule.onNodeWithText(text(R.string.wifi_export_show_csv)).performClick()
        rule.onNodeWithText(comparisonCsv(result)).assertExists()
        rule.onNodeWithText(text(R.string.wifi_survey_compare_close)).performClick()
        rule.onNodeWithText("Landing").assertIsDisplayed()
        rule.runOnIdle { assertEquals(listOf(1L to 2L, 1L to 2L), requests) }
    }

    private fun summary(session: WifiSurveySessionEntity) = WifiSurveySessionSummary(
        session.id, session.name, session.ssid, session.startedAt, session.endedAt,
        pointCount = 1, worstRssi = -75, bestRssi = -65,
    )

    private fun text(resource: Int): String = ApplicationProvider.getApplicationContext<Context>().getString(resource)
}
