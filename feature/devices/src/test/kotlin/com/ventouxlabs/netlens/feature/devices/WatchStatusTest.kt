package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.data.preferences.WatchRunRecord
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import com.ventouxlabs.netlens.feature.devices.model.DevicesUiState
import com.ventouxlabs.netlens.feature.devices.model.shownReason
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WatchStatusTest {

    @Test
    fun `a run that checked needs no reason`() {
        assertNull(WatchRunRecord(lastSweptAt = 5, lastAttemptAt = 5, lastResult = WatchRunResult.SWEPT).shownReason())
    }

    @Test
    fun `each run that did not check says why`() {
        listOf(WatchRunResult.SKIPPED_BY_VPN, WatchRunResult.NOT_ON_WATCHED_NETWORK, WatchRunResult.FAILED).forEach {
            assertEquals(it, WatchRunRecord(lastSweptAt = 1, lastAttemptAt = 2, lastResult = it).shownReason())
        }
    }

    @Test
    fun `nothing recorded says nothing, and so does a result with no time`() {
        assertNull(WatchRunRecord().shownReason())
        assertNull(WatchRunRecord(lastResult = WatchRunResult.FAILED).shownReason())
    }

    private val home = WatchedNetworkEntity(displayName = "Home", gatewayMac = "aa:bb:cc:dd:ee:ff", subnet = "192.168.1.0/24", watchEnabled = true)

    @Test
    fun `the status line shows only for a switched-on watch with a watched network`() {
        assertTrue(DevicesUiState(masterWatchEnabled = true, watchedNetworks = listOf(home)).showWatchStatus)
        assertFalse(DevicesUiState(masterWatchEnabled = false, watchedNetworks = listOf(home)).showWatchStatus)
        assertFalse(DevicesUiState(masterWatchEnabled = true, watchedNetworks = emptyList()).showWatchStatus)
        assertFalse(DevicesUiState(masterWatchEnabled = true, watchedNetworks = listOf(home.copy(watchEnabled = false))).showWatchStatus)
    }
}
