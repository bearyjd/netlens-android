package com.ventouxlabs.netlens.feature.tls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TlsHostChipsTest {
    @get:Rule
    val rule = createComposeRule()

    private val sources = HostSuggestionSources(null, "example.com", listOf(NamedHost("Site", "site.example")))
    private val picked = mutableListOf<String>()
    private var inspected = 0
    private var portChanged = 0

    private fun render(host: String = "", isRunning: Boolean = false) = rule.setContent {
        TlsInputForm(
            host = host,
            portText = "8443",
            isRunning = isRunning,
            onHostChange = { picked += it },
            onPortChange = { portChanged++ },
            onInspect = { inspected++ },
            suggestions = sources,
        )
    }

    @Test
    fun aTapFillsTheHostAndStartsNothing() {
        render()
        rule.onNodeWithText("example.com").performClick()
        rule.onNodeWithText("Site").performClick()
        assertEquals(listOf("example.com", "site.example"), picked)
        assertEquals(0, inspected)
        assertEquals(0, portChanged)
    }

    @Test
    fun theHostAlreadyTypedIsNotOfferedAgain() {
        render(host = "example.com")
        rule.onNodeWithText("Site").assertExists()
        // Only the field's own text remains; a chip would make this node ambiguous.
        rule.onNodeWithText("example.com", useUnmergedTree = true).assertExists()
    }

    @Test
    fun noChipsWhileAnInspectionIsGoing() {
        render(host = "site.example", isRunning = true)
        rule.onNodeWithText("example.com").assertDoesNotExist()
        rule.onNodeWithText("Site").assertDoesNotExist()
    }
}
