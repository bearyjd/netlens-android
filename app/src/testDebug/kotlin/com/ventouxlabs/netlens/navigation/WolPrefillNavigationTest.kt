package com.ventouxlabs.netlens.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real activity and nav host: the `wol` route's query has to reach the screen's MAC field. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class WolPrefillNavigationTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test
    fun aWakeOnLanLinkFillsTheMacField() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val link = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("netlens://feature/wol?query=aa:bb:cc:dd:ee:10"))
        ActivityScenario.launch<MainActivity>(link).use {
            val filled = hasSetTextAction() and hasText("AA:BB:CC:DD:EE:10")
            rule.waitUntilAtLeastOneExists(filled, timeoutMillis = 10_000)
            rule.onNode(filled).assertIsDisplayed()
        }
    }
}
