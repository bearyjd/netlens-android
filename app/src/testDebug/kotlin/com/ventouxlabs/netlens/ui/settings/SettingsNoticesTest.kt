package com.ventouxlabs.netlens.ui.settings

import android.app.Application
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.data.testing.FakeDataStore
import com.ventouxlabs.netlens.core.data.testing.FakeKeyValueStore
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opens the notices dialog against the merged assets of the variant under test, so it runs once per
 * flavor and fails if the notices from core:iperf or feature:dns are not packaged. The licenses require
 * the text to ship, and the screen shows an empty dialog, not an error, when the asset is missing.
 *
 * In src/testDebug because the Compose test activity is declared only in the debug manifest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [29])
class SettingsNoticesTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `the open-source notices dialog shows the packaged notices`() {
        val viewModel = SettingsViewModel(UserPreferencesRepository(FakeDataStore(), FakeKeyValueStore()))
        compose.setContent { SettingsScreen(onBack = {}, onOpenWidgetSettings = {}, viewModel = viewModel) }

        compose.onNodeWithText(context.getString(R.string.settings_open_source_notices))
            .performScrollTo()
            .performClick()

        compose.onNodeWithText("(ESnet)", substring = true)
            .assert(hasText("Lawrence Berkeley National Laboratory", substring = true))
            .assert(hasText("Damien Miller", substring = true))
            .assert(hasText("The NetBSD Foundation", substring = true))
            .assert(hasText("Peter Doornbosch", substring = true))
            .assert(hasText("GNU LESSER GENERAL PUBLIC LICENSE", substring = true))
    }
}
