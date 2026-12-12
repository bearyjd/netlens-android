package com.ventouxlabs.netlens.feature.wifi

import app.cash.paparazzi.Paparazzi
import com.ventouxlabs.netlens.core.data.model.WifiSurveySessionEntity
import com.ventouxlabs.netlens.feature.wifi.engine.ComparedSpot
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyApComparison
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyComparison
import org.junit.Rule
import org.junit.Test

class SurveyComparisonRenderTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Test
    fun `matched signal deltas and skipped spots compose together`() {
        val earlier = WifiSurveySessionEntity(id = 1, name = "First walk", ssid = null, startedAt = 10, endedAt = 20)
        val later = earlier.copy(id = 2, name = "Second walk", startedAt = 30, endedAt = 40)
        val comparison = SurveyComparison(
            earlier, later,
            spots = listOf(
                ComparedSpot("Kitchen", -75, -60, SurveyApComparison.DIFFERENT),
                ComparedSpot("Attic", -60, -70, SurveyApComparison.UNKNOWN),
            ),
            ambiguousNames = 1,
            unmatchedNames = 2,
        )
        paparazzi.snapshot { SurveyComparisonContent(comparison) }
    }
}
