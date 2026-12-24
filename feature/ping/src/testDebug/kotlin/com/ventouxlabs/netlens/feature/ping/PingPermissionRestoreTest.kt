package com.ventouxlabs.netlens.feature.ping

import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.feature.ping.model.PingMode
import com.ventouxlabs.netlens.feature.ping.model.PingUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A rotation while the notification permission dialog is open recreates the screen. */
@RunWith(RobolectricTestRunner::class)
// The permission exists from API 33; Robolectric does not grant it.
@Config(sdk = [34])
class PingPermissionRestoreTest {
    @get:Rule
    val rule = createComposeRule()

    private var requestCode: Int? = null

    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            this@PingPermissionRestoreTest.requestCode = requestCode
        }
    }

    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = registry
    }

    @Test
    fun theAnswerAfterARecreationStartsTheRequestedPing() {
        val started = mutableListOf<Pair<String, Int>>()
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                PingContent(
                    state = PingUiState(host = "nas.local", mode = PingMode.CONTINUOUS, selectedCount = 8),
                    onHostChange = {},
                    onModeChanged = {},
                    onCountChanged = {},
                    onStartPing = { host, count -> started += host to count },
                    onStopPing = {},
                    onPausePing = {},
                    onResumePing = {},
                    onCopyResults = {},
                    onRecheckLocalNetwork = {},
                )
            }
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        rule.onNodeWithText(context.getString(R.string.ping_button_start)).performClick()

        restoration.emulateSavedInstanceStateRestore()
        rule.runOnIdle { registry.dispatchResult(checkNotNull(requestCode), true) }

        rule.runOnIdle { assertEquals(listOf("nas.local" to 8), started) }
    }
}
