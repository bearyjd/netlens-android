package com.ventouxlabs.netlens.feature.dnsleak

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ventouxlabs.netlens.feature.dnsleak.model.DnsLeakResult
import com.ventouxlabs.netlens.feature.dnsleak.model.DnsLeakUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "Not tested" is a claim about the check itself, so it shows only while there is no result. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DnsLeakStatusTest {
    @get:Rule
    val rule = createComposeRule()

    private fun render(state: DnsLeakUiState) = rule.setContent {
        DnsLeakContent(state = state, onRunTest = {})
    }

    @Test
    fun beforeAnyRunTheCardSaysNotTested() {
        render(DnsLeakUiState())
        rule.onNodeWithText("Not tested").assertExists()
    }

    @Test
    fun aRunningCheckDoesNotSayNotTested() {
        render(DnsLeakUiState(isLoading = true))
        rule.onNodeWithText("Not tested").assertDoesNotExist()
    }

    @Test
    fun aFailedCheckIsNotReportedAsNotTested() {
        render(DnsLeakUiState(result = DnsLeakResult.Error("Timed out")))
        rule.onNodeWithText("Test Failed").assertExists()
        rule.onNodeWithText("Not tested").assertDoesNotExist()
    }
}
