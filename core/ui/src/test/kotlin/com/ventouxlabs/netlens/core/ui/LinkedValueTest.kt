package com.ventouxlabs.netlens.core.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LinkedValueTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun appliesEachNewValueOnceAndSkipsTheFirstAndMissingOnes() {
        val link = mutableStateOf<String?>("first.example")
        val applied = mutableListOf<String>()
        val restoration = StateRestorationTester(rule)
        restoration.setContent { OnNewLinkedValue(link.value) { applied.add(it) } }

        rule.runOnIdle { link.value = "second.example" }
        rule.waitForIdle()
        restoration.emulateSavedInstanceStateRestore()
        rule.runOnIdle { link.value = null }
        rule.waitForIdle()
        rule.runOnIdle { link.value = "second.example" }
        rule.waitForIdle()

        assertEquals(listOf("second.example", "second.example"), applied)
    }
}
