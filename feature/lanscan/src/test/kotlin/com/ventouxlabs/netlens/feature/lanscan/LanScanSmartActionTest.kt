package com.ventouxlabs.netlens.feature.lanscan

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.feature.lanscan.model.LanScanUiState
import com.ventouxlabs.netlens.feature.lanscan.model.ScanRangeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LanScanSmartActionTest {
    @get:Rule
    val rule = createComposeRule()

    private val suggested = "192.168.24.0/24"
    private val starts = mutableListOf<String>()

    private val button
        get() = rule.onNodeWithText(
            ApplicationProvider.getApplicationContext<Context>().getString(R.string.lanscan_smart_scan, suggested),
        )

    @Test
    fun completedSwipeStartsTheSuggestedScanExactlyOnce() {
        render()
        drag(horizontalDp = 120) { up() }
        rule.runOnIdle { assertEquals(listOf(suggested), starts) }
    }

    @Test
    fun tapStartsTheSameSuggestedScanExactlyOnce() {
        render()
        button.performClick()
        rule.runOnIdle { assertEquals(listOf(suggested), starts) }
    }

    @Test
    fun cancelledShortAndVerticalDragsDoNotStartScanning() {
        render()
        drag(horizontalDp = 120) { cancel() }
        drag(horizontalDp = 35) { up() }
        drag(verticalDp = 100) { up() }
        rule.runOnIdle { assertTrue(starts.isEmpty()) }
    }

    @Test
    fun nonemptyCustomInputDoesNotOfferTheSmartAction() {
        render(customRange = "10.0.1.0/24")
        button.assertDoesNotExist()
        rule.runOnIdle { assertTrue(starts.isEmpty()) }
    }

    private fun drag(horizontalDp: Int = 0, verticalDp: Int = 0, finish: TouchInjectionScope.() -> Unit) {
        val (startPadding, horizontal, vertical) = with(rule.density) {
            Triple(12.dp.toPx(), horizontalDp.dp.toPx(), verticalDp.dp.toPx())
        }
        button.performTouchInput {
            down(centerLeft + Offset(startPadding, 0f))
            moveBy(Offset(horizontal, vertical))
            finish()
        }
    }

    private fun render(customRange: String = "") {
        val mode = if (customRange.isEmpty()) ScanRangeMode.AUTO else ScanRangeMode.CUSTOM
        rule.setContent {
            Column {
                ScanTabContent(
                    uiState = LanScanUiState(rangeMode = mode, customRange = customRange, smartScanRange = suggested),
                    showCustomField = mode == ScanRangeMode.CUSTOM,
                    onRangeModeChanged = {}, onCustomRangeChanged = {},
                    onManualLatitudeChanged = {}, onManualLongitudeChanged = {},
                    onCaptureLocation = {}, onClearLocation = {}, onShowManualEntry = {},
                    onScanWithCidr = {}, onStartScan = {}, onDeviceClick = {},
                    onSmartScan = { starts.add(it) },
                )
            }
        }
    }
}
