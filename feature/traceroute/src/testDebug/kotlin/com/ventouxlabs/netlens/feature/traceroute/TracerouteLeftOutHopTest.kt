package com.ventouxlabs.netlens.feature.traceroute

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import com.ventouxlabs.netlens.core.network.testing.FakeProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.testing.testLocalTargetAccess
import com.ventouxlabs.netlens.feature.traceroute.engine.FakeTracer
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A public route shows no notice, so the text on its left-out hops has to follow access by itself. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-port")
class TracerouteLeftOutHopTest {
    @get:Rule
    val rule = createComposeRule()

    private val access = FakeLocalNetworkAccess(denied = true)
    private val tracer = FakeTracer().apply { hops = listOf(TracerouteHop(hopNumber = 1, ip = "192.168.1.1")) }
    private val owner = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }

    private fun leaveForSettingsAndReturn(allow: Boolean) {
        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.STARTED }
        access.denied = !allow
        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
    }

    @Test
    fun returningWithAccessAllowedEndsTheInstructions() {
        val viewModel = TracerouteViewModel(
            tracer,
            FakeTracerouteHistoryDao(),
            FakeHopGeolocator(),
            FakeProbeInterceptionDetector(),
            SavedStateHandle(),
            testLocalTargetAccess(access),
        )
        rule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED }
        rule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                TracerouteContent(
                    state = state,
                    onHostChange = {},
                    onStartTrace = {},
                    onStopTrace = {},
                    onNavigateToTool = { _, _ -> },
                    onRecheckLocalNetwork = viewModel::refreshLocalNetworkAccess,
                )
            }
        }
        rule.runOnUiThread { viewModel.startTrace("8.8.8.8") }
        rule.waitUntil { viewModel.state.value.run { completedHost != null && !isBusy } }
        rule.runOnUiThread { viewModel.measureHops() }
        rule.waitUntil { viewModel.state.value.run { rounds == 1 && !isBusy } }
        val instructions = rule.onNodeWithText("Android is blocking NetLens", substring = true)
        instructions.assertIsDisplayed()

        leaveForSettingsAndReturn(allow = false)
        instructions.assertIsDisplayed()

        leaveForSettingsAndReturn(allow = true)
        instructions.assertDoesNotExist()
        rule.onNodeWithText("Not measured in the last round", substring = true).assertIsDisplayed()
    }
}
