package com.ventouxlabs.netlens.ui.home.latency

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.ui.UiText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LatencyDetailCardErrorTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aRefusedHostIsExplainedOnTheCard() {
        rule.setContent {
            LatencyDetailCard(
                state = LatencyMonitorState(
                    isEnabled = true,
                    host = "google com",
                    error = UiText.Resource(R.string.latency_error_invalid_host),
                ),
                onToggleEnabled = {},
                onConfigure = {},
                onDismissConfig = {},
                onSaveConfig = { _, _ -> },
            )
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        rule.onNodeWithText(context.getString(R.string.latency_error_invalid_host)).assertIsDisplayed()
    }
}
