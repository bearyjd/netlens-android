package com.ventouxlabs.netlens.feature.mdns

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.ventouxlabs.netlens.feature.mdns.model.MdnsUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.ventouxlabs.netlens.core.ui.R as CoreUiR

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w411dp-h891dp")
class MdnsBlockedScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theNoticeReplacesTheNoServicesResult() {
        compose.setContent {
            MdnsContent(uiState = MdnsUiState(localNetworkBlocked = true), onStartScan = {}, onStopScan = {}, onBack = {})
        }

        compose.onNodeWithText(compose.activity.getString(CoreUiR.string.local_network_blocked_title)).assertIsDisplayed()
        compose.onNodeWithText("No services discovered").assertDoesNotExist()
    }
}
