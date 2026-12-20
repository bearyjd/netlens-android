package com.ventouxlabs.netlens.feature.tls

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.ventouxlabs.netlens.core.data.preferences.TlsTargetOptions
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveTlsNameTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun defaultsToTheCheckedHostAndKeepsAnEditAcrossRestoration() {
        val restore = StateRestorationTester(rule)
        val state = mutableStateOf(SavedTlsTargetsState(draft = TlsTargetOptions("router.local", 8443)))
        var saved = ""
        restore.setContent {
            SaveTlsTargetDialog(state.value, onSave = { saved = it }, onDismiss = {})
        }
        rule.onNodeWithText("router.local").assertExists()
        rule.onNode(hasSetTextAction()).performTextReplacement("My router")
        restore.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("Save").performClick()
        assertEquals("My router", saved)
    }
}
