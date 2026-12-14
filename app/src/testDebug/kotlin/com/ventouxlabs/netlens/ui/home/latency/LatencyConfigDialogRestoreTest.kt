package com.ventouxlabs.netlens.ui.home.latency

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LatencyConfigDialogRestoreTest {
    @get:Rule
    val rule = createComposeRule()

    // A rotation recreates the activity; the view model keeps the dialog open.
    @Test
    fun theTypedHostAndThresholdSurviveRecreation() {
        var saved: Pair<String, Int>? = null
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            LatencyDetailCard(
                state = LatencyMonitorState(isEnabled = true, isConfiguring = true),
                onToggleEnabled = {},
                onConfigure = {},
                onDismissConfig = {},
                onSaveConfig = { host, thresholdMs -> saved = host to thresholdMs },
            )
        }
        rule.onNode(hasSetTextAction()).performTextReplacement("nas.local")
        rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(500f) }

        restoration.emulateSavedInstanceStateRestore()

        val context = ApplicationProvider.getApplicationContext<Context>()
        rule.onNodeWithText(context.getString(R.string.latency_save)).performClick()
        rule.runOnIdle { assertEquals("nas.local" to 500, saved) }
    }
}
