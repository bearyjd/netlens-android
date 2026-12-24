package com.ventouxlabs.netlens.core.ui

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocalNetworkBlockedNoticeTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun theButtonOpensThisAppsSettingsPage() {
        rule.setContent { LocalNetworkBlockedNotice(onRecheck = {}) }

        rule.onNodeWithText(context.getString(R.string.permission_open_settings)).performClick()

        val started = shadowOf(context as Application).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
        assertEquals("package:${context.packageName}", started.dataString)
    }

    @Test
    fun theNoticeIsAnnouncedPolitely() {
        rule.setContent { LocalNetworkBlockedNotice(onRecheck = {}) }

        rule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite) and
                hasAnyDescendant(hasText(context.getString(R.string.local_network_blocked_title))),
        ).assertIsDisplayed()
    }

    @Test
    fun returningFromSettingsReadsTheStateAgain() {
        var denied = true
        var shown by mutableStateOf(true)
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                if (shown) LocalNetworkBlockedNotice(onRecheck = { shown = denied })
            }
        }
        val title = rule.onNodeWithText(context.getString(R.string.local_network_blocked_title))
        title.assertIsDisplayed()

        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        denied = false
        title.assertIsDisplayed()
        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }

        title.assertDoesNotExist()
    }
}
