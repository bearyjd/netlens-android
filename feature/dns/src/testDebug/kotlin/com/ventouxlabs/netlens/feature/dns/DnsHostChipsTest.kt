package com.ventouxlabs.netlens.feature.dns

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import com.ventouxlabs.netlens.feature.dns.model.DnsLookupUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DnsHostChipsTest {
    @get:Rule
    val rule = createComposeRule()

    private val sources = HostSuggestionSources(last = "example.com", saved = listOf(NamedHost("Mail", "mail.example.org")))
    private val picked = mutableListOf<String>()
    private var lookups = 0

    private fun render(state: DnsLookupUiState) = rule.setContent {
        DnsLookupContent(
            state = state,
            onDomainChanged = { picked += it },
            onTypeToggled = {},
            onDetailsToggled = {},
            onLookup = { lookups++ },
            onNavigateToTool = { _, _ -> },
            suggestions = sources,
        )
    }

    @Test
    fun aTapFillsTheFieldAndStartsNothing() {
        render(DnsLookupUiState())
        rule.onNodeWithText("example.com").performClick()
        rule.onNodeWithText("Mail").performClick()
        assertEquals(listOf("example.com", "mail.example.org"), picked)
        assertEquals(0, lookups)
    }

    @Test
    fun theDomainAlreadyTypedIsNotOfferedAgain() {
        render(DnsLookupUiState(domain = "example.com"))
        rule.onNodeWithText("Mail").assertExists()
        rule.onNodeWithText("example.com", useUnmergedTree = true).assertExists() // the field's own text
        rule.onNodeWithText("example.com").performClick() // only one node: the field
    }

    @Test
    fun theChipsStayButCannotBeTappedWhileALookupIsRunning() {
        render(DnsLookupUiState(domain = "nas.local", isLoading = true))
        rule.onNodeWithText("Mail").assertIsNotEnabled()
        rule.onNodeWithText("example.com").assertIsNotEnabled()
    }

    @Test
    fun theChipsCanBeTappedWhenNothingIsRunning() {
        render(DnsLookupUiState())
        rule.onNodeWithText("Mail").assertIsEnabled()
    }

    @Test
    fun aSavedChipIsAnnouncedWithItsDomain() {
        render(DnsLookupUiState())
        rule.onNodeWithContentDescription("Mail, mail.example.org").assertExists()
    }
}
