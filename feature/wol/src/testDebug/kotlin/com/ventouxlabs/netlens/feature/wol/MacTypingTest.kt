package com.ventouxlabs.netlens.feature.wol

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolHistoryDao
import com.ventouxlabs.netlens.feature.wol.dao.FakeWolTargetDao
import com.ventouxlabs.netlens.feature.wol.engine.FakeWolSender
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Typing a MAC one key at a time (#348). Formatting the value itself moved the text under the cursor,
 * so typed characters came out in the wrong order while a paste looked fine. The add-target dialog
 * uses the same field; a text field in a dialog never goes idle here, so it is not typed into.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class MacTypingTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var viewModel: WolViewModel
    private val field get() = rule.onNode(hasSetTextAction() and hasText("MAC Address"))

    @Before
    fun render() {
        viewModel = WolViewModel(FakeWolSender(), FakeWolTargetDao(), FakeWolHistoryDao(), SavedStateHandle(), FakeLocalNetworkAccess())
        rule.setContent { WolScreen(viewModel = viewModel) }
    }

    private fun SemanticsNodeInteraction.type(text: String) = text.forEach { performTextInput(it.toString()) }

    private fun shown() = field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text

    @Test
    fun typedCharactersStayInOrder() {
        field.type("aabbccddee10")
        assertEquals("AA:BB:CC:DD:EE:10", viewModel.state.value.macInput)
        assertEquals("AA:BB:CC:DD:EE:10", shown())
    }

    @Test
    fun typedSeparatorsAndExtraCharactersAreIgnored() {
        field.type("AA:BB-CC:DD:EE:10:FF")
        assertEquals("AA:BB:CC:DD:EE:10", viewModel.state.value.macInput)
    }

    @Test
    fun aPastedMacIsAccepted() {
        field.performTextInput("aa-bb-cc-dd-ee-10")
        assertEquals("AA:BB:CC:DD:EE:10", viewModel.state.value.macInput)
    }

    @Test
    fun backspaceAcrossASeparatorRemovesOneDigit() {
        field.type("aabbc")
        field.performKeyInput { pressKey(Key.Backspace) }
        assertEquals("AA:BB", viewModel.state.value.macInput)
        field.performKeyInput { pressKey(Key.Backspace) }
        assertEquals("AA:B", viewModel.state.value.macInput)
    }

    @Test
    fun aCharacterTypedInTheMiddleGoesWhereTheCursorIs() {
        field.type("aabbdd")
        field.performTextInputSelection(TextRange(4))
        field.type("cc")
        assertEquals("AA:BB:CC:DD", viewModel.state.value.macInput)
    }
}
