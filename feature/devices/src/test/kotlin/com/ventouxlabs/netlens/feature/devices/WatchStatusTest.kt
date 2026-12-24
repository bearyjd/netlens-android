package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.data.model.WatchedNetworkEntity
import com.ventouxlabs.netlens.core.data.preferences.WatchRunRecord
import com.ventouxlabs.netlens.core.data.preferences.WatchRunResult
import com.ventouxlabs.netlens.feature.devices.model.DevicesUiState
import com.ventouxlabs.netlens.feature.devices.model.label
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
        listOf(WatchRunResult.SKIPPED_BY_VPN, WatchRunResult.NOT_ON_WATCHED_NETWORK, WatchRunResult.COULD_NOT_VERIFY, WatchRunResult.LOCAL_NETWORK_BLOCKED, WatchRunResult.FAILED).forEach {
            assertEquals(it, WatchRunRecord(lastSweptAt = 1, lastAttemptAt = 2, lastResult = it).shownReason())
        }
    }

    @Test
    fun `nothing recorded says nothing, and so does a result with no time`() {
        assertNull(WatchRunRecord().shownReason())
        assertNull(WatchRunRecord(lastResult = WatchRunResult.FAILED).shownReason())
    }

    private val home = WatchedNetworkEntity(displayName = "Home", identityKey = "gw-mac:aabbccddeeff", subnet = "192.168.1.0/24", watchEnabled = true)

    @Test
    fun `a watched network is labelled by its name or subnet, flattened, and never by its key`() {
        assertEquals("Home", home.label())
        assertEquals("192.168.1.0/24", home.copy(displayName = null).label())
        assertEquals("HomeWiFi", home.copy(displayName = "Home\u202EWi\u200BFi\n").label())
        assertEquals("192.168.9.0/24", home.copy(displayName = "\u202E\u200B", subnet = "192.168.9.0/24\u202E").label())
        listOf(home, home.copy(displayName = null), home.copy(displayName = "")).forEach {
            assertFalse(it.label().contains("gw-mac"), it.label())
        }
    }

    @Test
    fun `the status line shows only for a switched-on watch with a watched network`() {
        assertTrue(DevicesUiState(masterWatchEnabled = true, watchedNetworks = listOf(home)).showWatchStatus)
        assertFalse(DevicesUiState(masterWatchEnabled = false, watchedNetworks = listOf(home)).showWatchStatus)
        assertFalse(DevicesUiState(masterWatchEnabled = true, watchedNetworks = emptyList()).showWatchStatus)
        assertFalse(DevicesUiState(masterWatchEnabled = true, watchedNetworks = listOf(home.copy(watchEnabled = false))).showWatchStatus)
    }

    @Test
    fun `the blocked notice follows the current state of a running watch, not the last run`() {
        val on = DevicesUiState(masterWatchEnabled = true, watchedNetworks = listOf(home), localNetworkDenied = true)
        assertTrue(on.showLocalNetworkBlocked)
        assertFalse(on.copy(masterWatchEnabled = false).showLocalNetworkBlocked)
        val blockedRun = WatchRunRecord(lastAttemptAt = 2, lastResult = WatchRunResult.LOCAL_NETWORK_BLOCKED)
        assertFalse(on.copy(localNetworkDenied = false, watchRun = blockedRun).showLocalNetworkBlocked)
        // One notice at a time: with the local network blocked, turning the VPN off would not help.
        assertFalse(on.copy(watchSkippedByVpn = true).showWatchSkippedByVpn)
    }
}
