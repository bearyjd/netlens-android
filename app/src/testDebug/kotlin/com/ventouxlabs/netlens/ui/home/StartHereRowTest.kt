package com.ventouxlabs.netlens.ui.home

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.feature.posture.model.PostureUiState
import com.ventouxlabs.netlens.navigation.ToolDestination
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartHereRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val opened = mutableListOf<ToolDestination>()

    private fun title(tool: ToolDestination) = ApplicationProvider.getApplicationContext<Context>()
        .getString(R.string.home_start_here, tool.label)

    private fun show(state: HomeUiState) = rule.setContent {
        HomeContent(
            state = state,
            postureState = PostureUiState.Loading,
            onToolClick = { opened += it },
            onSettingsClick = {},
            onSearchQueryChanged = {},
            onToggleFavoritesEditing = {},
            onPostureRetry = {},
            metricsContent = {},
        )
    }

    @Test
    fun tappingTheRowOpensTheSuggestedTool() {
        show(HomeUiState(startHere = ToolDestination.LanScan))

        rule.onNodeWithText(title(ToolDestination.LanScan)).assertIsDisplayed().performClick()

        assertEquals(listOf(ToolDestination.LanScan), opened)
    }

    @Test
    fun theRowIsHiddenWhileSearching() {
        show(HomeUiState(startHere = ToolDestination.Diagnosis, searchQuery = "ping"))

        rule.onNodeWithText(title(ToolDestination.Diagnosis)).assertDoesNotExist()
    }

    @Test
    fun noSuggestionMeansNoRow() {
        show(HomeUiState())

        rule.onNodeWithText(title(ToolDestination.Diagnosis)).assertDoesNotExist()
        rule.onNodeWithText(title(ToolDestination.LanScan)).assertDoesNotExist()
    }
}
