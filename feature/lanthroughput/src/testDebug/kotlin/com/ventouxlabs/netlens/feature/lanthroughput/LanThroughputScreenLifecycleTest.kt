package com.ventouxlabs.netlens.feature.lanthroughput

import com.ventouxlabs.netlens.core.network.testing.FakeLocalNetworkAccess
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.ventouxlabs.netlens.feature.lanthroughput.model.RunState
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The test is foreground-only, and only the screen's lifecycle wiring enforces that. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [29])
class LanThroughputScreenLifecycleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val runner = FakeRunner().apply { gate = CompletableDeferred() }

    private fun startOnScreen(): LanThroughputViewModel {
        val viewModel = LanThroughputViewModel(runner, FakeHistoryDao(), FakeLocalNetworkAccess())
        compose.setContent { LanThroughputScreen(viewModel = viewModel) }
        compose.runOnUiThread {
            viewModel.setHost("192.168.1.50")
            viewModel.start()
        }
        compose.waitForIdle()
        assertEquals(RunState.Running, viewModel.state.value.run)
        return viewModel
    }

    @Test
    fun `stopping the activity cancels the running test`() {
        val viewModel = startOnScreen()

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.waitForIdle()

        assertTrue(runner.sawCancellation)
        assertEquals(RunState.Cancelled, viewModel.state.value.run)
    }

    @Test
    fun `pausing while still visible leaves the test running`() {
        val viewModel = startOnScreen()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.waitForIdle()

        assertFalse(runner.sawCancellation)
        assertEquals(RunState.Running, viewModel.state.value.run)
    }
}
