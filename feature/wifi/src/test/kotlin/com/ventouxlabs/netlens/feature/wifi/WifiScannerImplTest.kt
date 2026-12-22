package com.ventouxlabs.netlens.feature.wifi

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.ventouxlabs.netlens.feature.wifi.engine.WifiScannerImpl
import com.ventouxlabs.netlens.feature.wifi.engine.captureTimeMs
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowWifiManager

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WifiScannerImplTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager

    @Test
    fun captureTimeComesFromTheNewestResultAndIsNeverGuessed() {
        assertEquals(97_000L, captureTimeMs(listOf(1_000_000L, 7_000_000L), 10_000L, 100_000L))
        assertNull(captureTimeMs(emptyList(), 10_000L, 100_000L))
        assertNull(captureTimeMs(listOf(0L), 10_000L, 100_000L))
        assertNull(captureTimeMs(listOf(11_000_000L), 10_000L, 100_000L))
    }

    @Test
    fun updatedBroadcastIsASuccessfulRefreshDatedByTheResults() = runTest(UnconfinedTestDispatcher()) {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(5))
        shadowOf(wifiManager).setStartScanSucceeds(true)
        shadowOf(wifiManager).setScanResults(listOf(result(ageMs = 60_000)))

        WifiScannerImpl(context).scan().test {
            val before = System.currentTimeMillis()
            broadcast(updated = true)
            val snapshot = awaitItem()

            assertTrue(snapshot.refreshed)
            assertEquals("Home", snapshot.networks.single().ssid)
            val capturedAt = requireNotNull(snapshot.capturedAtMs)
            assertTrue(capturedAt in (before - 61_000)..(System.currentTimeMillis() - 59_000))
            // The shadow's own startScan broadcast may follow the one under test.
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun reportedWidthAndCentresAreKeptAndAnUnknownWidthIsNotGuessed() = runTest(UnconfinedTestDispatcher()) {
        shadowOf(wifiManager).setStartScanSucceeds(false)
        shadowOf(wifiManager).setScanResults(
            listOf(ScanResult.CHANNEL_WIDTH_40MHZ, ScanResult.CHANNEL_WIDTH_320MHZ, 99).map { width ->
                result(ageMs = 0).apply {
                    channelWidth = width
                    centerFreq0 = 2447
                    centerFreq1 = 5
                }
            },
        )

        WifiScannerImpl(context).scan().test {
            val networks = awaitItem().networks

            assertEquals(listOf(40, 320, 0), networks.map { it.channelWidth })
            assertTrue(networks.all { it.centerFrequency0 == 2447 && it.centerFrequency1 == 5 })
        }
    }

    @Test
    fun broadcastWithoutNewResultsIsNotASuccess() = runTest(UnconfinedTestDispatcher()) {
        shadowOf(wifiManager).setStartScanSucceeds(true)

        WifiScannerImpl(context).scan().test {
            broadcast(updated = false)

            assertFalse(awaitItem().refreshed)
        }
    }

    @Test
    fun rejectedRequestReportsTheCacheAsNotRefreshed() = runTest(UnconfinedTestDispatcher()) {
        shadowOf(wifiManager).setStartScanSucceeds(false)
        shadowOf(wifiManager).setScanResults(listOf(result(ageMs = 0)))

        WifiScannerImpl(context).scan().test {
            val snapshot = awaitItem()

            assertFalse(snapshot.refreshed)
            assertEquals(1, snapshot.networks.size)
        }
    }

    @Test
    @Config(shadows = [ThrowingStartScanShadow::class])
    fun throwingRequestLeavesNoReceiverRegistered() = runTest(UnconfinedTestDispatcher()) {
        val before = scanReceiverCount()

        WifiScannerImpl(context).scan().test {
            assertTrue(awaitError() is SecurityException)
        }

        assertEquals(before, scanReceiverCount())
    }

    @Test
    fun unansweredRequestEndsAsNotRefreshed() = runTest {
        shadowOf(wifiManager).setStartScanSucceeds(true)

        WifiScannerImpl(context).scan().test {
            assertFalse(awaitItem().refreshed)
            assertEquals(WifiScannerImpl.SCAN_TIMEOUT_MS, testScheduler.currentTime)
        }
    }

    private fun scanReceiverCount(): Int =
        shadowOf(context as Application).registeredReceivers.count {
            it.intentFilter.hasAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        }

    private fun broadcast(updated: Boolean) {
        context.sendBroadcast(
            Intent(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                .putExtra(WifiManager.EXTRA_RESULTS_UPDATED, updated),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun result(ageMs: Long) = ScanResult().apply {
        SSID = "Home"
        BSSID = "aa:bb:cc:dd:ee:01"
        frequency = 2437
        level = -45
        capabilities = "[WPA2-PSK]"
        timestamp = (SystemClock.elapsedRealtime() - ageMs) * 1000
    }
}

@Implements(WifiManager::class)
class ThrowingStartScanShadow : ShadowWifiManager() {
    @Implementation
    override fun startScan(): Boolean = throw SecurityException("refused")
}
