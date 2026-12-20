package com.ventouxlabs.netlens.feature.tls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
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

    private val sources = HostSuggestionSources(
        null,
        "example.com",
        listOf(NamedHost("Site", "site.example", 8443)),
    )
    private val hosts = mutableListOf<String>()
    private val ports = mutableListOf<String>()
    private var inspected = 0

    private fun render(
        host: String = "",
        isRunning: Boolean = false,
        portText: String = "443",
        suggestions: HostSuggestionSources = sources,
    ) = rule.setContent {
        TlsInputForm(
            host = host,
            portText = portText,
            isRunning = isRunning,
            onHostChange = { hosts += it },
            onPortChange = { ports += it },
            onInspect = { inspected++ },
            suggestions = suggestions,
        )
    }

    @Test
    fun pasteReadsOnlyOnTapAndPreservesPortWithoutStarting() {
        val clipboard = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(android.content.ClipboardManager::class.java)!!
        render(suggestions = HostSuggestionSources())
        rule.waitForIdle()
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", "example.org"))
        rule.onNodeWithText("Paste").performClick()
        assertEquals(listOf("example.org"), hosts)
        assertEquals(emptyList<String>(), ports)
        assertEquals(0, inspected)
    }

    @Test
    fun aSavedChipFillsTheHostAndItsPortAndStartsNothing() {
        render()
        rule.onNodeWithText("Site").performClick()
        assertEquals(listOf("site.example"), hosts)
        assertEquals(listOf("8443"), ports)
        assertEquals(0, inspected)
    }

    @Test
    fun theLastHostChipFillsTheHostAndLeavesThePortAlone() {
        render()
        rule.onNodeWithText("example.com").performClick()
        assertEquals(listOf("example.com"), hosts)
        assertEquals(emptyList<String>(), ports)
        assertEquals(0, inspected)
    }

    @Test
    fun aSavedChipShowsItsPortAndIsAnnouncedWithIt() {
        render()
        rule.onNodeWithContentDescription("Site, site.example:8443").assertExists()
    }

    @Test
    fun theHostAlreadyTypedIsNotOfferedAgain() {
        render(host = "example.com")
        rule.onNodeWithText("Site").assertExists()
        // Only the field's own text remains; a chip would make this node ambiguous.
        rule.onNodeWithText("example.com", useUnmergedTree = true).assertExists()
    }

    @Test
    fun theChipsStayButCannotBeTappedWhileAnInspectionIsGoing() {
        render(host = "other.example", isRunning = true)
        rule.onNodeWithText("example.com").assertIsNotEnabled()
        rule.onNodeWithText("Site").assertIsNotEnabled()
    }

    @Test
    fun theChipsCanBeTappedWhenNothingIsRunning() {
        render()
        rule.onNodeWithText("example.com").assertIsEnabled()
    }

    @Test
    fun thePortFieldKeepsOnlyDigits() {
        render(portText = "")
        rule.onNode(hasSetTextAction() and hasText("Port")).performTextInput("84a4-3 ")
        assertEquals(listOf("8443"), ports.takeLast(1))
        assertEquals(emptyList<String>(), hosts)
    }

    @Test
    fun theExampleHostStillFillsTheHostThroughTheForm() {
        render(suggestions = HostSuggestionSources())
        val node = rule.onNode(hasSetTextAction() and hasText("Hostname")).fetchSemanticsNode()
        val action = node.config.getOrNull(SemanticsActions.CustomActions)!!.single()
        assertEquals("Use example example.com", action.label)
        rule.runOnUiThread { action.action() }
        assertEquals(listOf("example.com"), hosts)
    }
}
