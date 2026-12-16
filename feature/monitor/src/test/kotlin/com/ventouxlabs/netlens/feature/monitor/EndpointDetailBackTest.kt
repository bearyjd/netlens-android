package com.ventouxlabs.netlens.feature.monitor

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.ventouxlabs.netlens.core.data.model.MonitoredEndpoint
import com.ventouxlabs.netlens.feature.monitor.model.MonitorUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EndpointDetailBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun systemBackClosesTheDetailRatherThanTheScreen() {
        var closed = 0
        var left = 0
        rule.setContent {
            MonitorContent(
                state = MonitorUiState(selectedEndpoint = MonitoredEndpoint(id = 1, url = "https://example.com", label = "Site")),
                onAddEndpoint = { _, _, _, _ -> }, onRemoveEndpoint = {}, onSelectEndpoint = {},
                onDeselectEndpoint = { closed++ }, onDismissError = {}, onCheckNow = {}, onBack = { left++ },
            )
        }

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()

        assertEquals(1, closed)
        assertEquals(0, left)
    }
}
