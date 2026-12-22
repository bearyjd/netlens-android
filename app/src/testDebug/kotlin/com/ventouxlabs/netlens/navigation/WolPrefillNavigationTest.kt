package com.ventouxlabs.netlens.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.ventouxlabs.netlens.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real nav host and Hilt graph: the `wol` route's query has to reach the screen's MAC field. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class WolPrefillNavigationTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theRoutesMacReachesTheField() = open("wol?query=AA%3ABB%3ACC%3ADD%3AEE%3A10") {
        rule.onNode(hasSetTextAction() and hasText("AA:BB:CC:DD:EE:10")).assertIsDisplayed()
    }

    @Test
    fun openedOnItsOwnTheBroadcastAddressIsTheDefault() = open("wol") {
        rule.onNode(hasSetTextAction() and hasText("255.255.255.255")).assertIsDisplayed()
    }

    private fun open(route: String, check: () -> Unit) {
        // Only created, never shown: hiltViewModel() needs a Hilt activity as its context. Launching
        // it would start the whole home screen, which leaves later Compose tests waiting for idle.
        Robolectric.buildActivity(MainActivity::class.java).use { host ->
            val activity = host.create().get()
            lateinit var nav: NavHostController
            rule.setContent {
                CompositionLocalProvider(LocalContext provides activity) {
                    nav = rememberNavController()
                    // An empty share chooser stands in for the home screen as the start destination.
                    NetLensNavHost(nav, shareChooser = {})
                }
            }
            rule.runOnIdle { nav.navigate(route) }
            check()
        }
    }
}
