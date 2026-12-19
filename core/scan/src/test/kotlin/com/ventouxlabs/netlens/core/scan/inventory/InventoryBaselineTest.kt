package com.ventouxlabs.netlens.core.scan.inventory

import com.ventouxlabs.netlens.core.scan.identity.IdentityHarness
import com.ventouxlabs.netlens.core.scan.identity.MAC1
import com.ventouxlabs.netlens.core.scan.identity.MAC2
import com.ventouxlabs.netlens.core.scan.identity.MAC3
import com.ventouxlabs.netlens.core.scan.identity.lan
import com.ventouxlabs.netlens.core.scan.network.NetworkContext
import com.ventouxlabs.netlens.core.scan.network.NetworkKey
import com.ventouxlabs.netlens.core.scan.network.NetworkKey.Kind
import com.ventouxlabs.netlens.core.scan.testing.RecordingNewDeviceNotifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The first scan of a watched network (networkId set, nothing ever seen under its key) raises no alerts. */
class InventoryBaselineTest {
    private val h = IdentityHarness()
    private val notifier = RecordingNewDeviceNotifier()
    private val repo = h.fakes.repository(notifier, autoMerge = false)

    private fun net(mac: String) = NetworkContext(listOf(NetworkKey(Kind.GATEWAY_MAC, mac)), "Net $mac")
    private val home = net("a")
    private val work = net("b")

    private suspend fun alertCount() = h.known.observeAlerts().first().size

    @Test
    fun `the first sweep of a watched network records devices and alerts on nothing`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = 7, network = home)

        assertEquals(2, h.known.allDevices.size)
        assertTrue(h.known.allDevices.all { it.networkId == 7L })
        assertEquals(0, notifier.batches.size)
        assertEquals(0, alertCount())
    }

    @Test
    fun `the second sweep notifies once for the one new device`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = 7, network = home)
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = 7, network = home)

        assertEquals(listOf(listOf("10.0.0.4")), notifier.batches.map { b -> b.map { it.ip } })
        assertEquals(1, alertCount())
    }

    @Test
    fun `a sweep that found no devices does not use up the baseline`() = runTest {
        repo.persistScan(emptyList(), networkId = 7, network = home)
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = 7, network = home)
        assertEquals(0, notifier.batches.size)
        assertEquals(0, alertCount())

        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = 7, network = home)
        assertEquals(1, notifier.batches.size)
    }

    @Test
    fun `re-watching under a new row id does not flood`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = 7, network = home)
        // Removed and watched again: new row id, same network key, devices already known.
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = 8, network = home)

        assertEquals(listOf(listOf("10.0.0.4")), notifier.batches.map { b -> b.map { it.ip } })
    }

    @Test
    fun `a foreground scan is never baselined`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = null, network = home)

        assertEquals(1, notifier.batches.size)
        assertEquals(2, notifier.batches.single().size)
        assertEquals(2, alertCount())
    }

    @Test
    fun `a watched sweep after a foreground scan of the same network alerts only on what is new`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null, network = home)
        notifier.batches.clear()

        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = 7, network = home)

        assertEquals(listOf(listOf("10.0.0.4")), notifier.batches.map { b -> b.map { it.ip } })
    }

    @Test
    fun `two watched networks are baselined independently even when they share a device`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = 7, network = home)
        // Work's first sweep: MAC1 moves its attribution to 9, MAC3 is new here. Baseline: silent.
        repo.persistScan(listOf(lan("10.1.0.3", MAC1), lan("10.1.0.9", MAC3)), networkId = 9, network = work)
        assertEquals(0, notifier.batches.size)

        // Home is not baselined again although its only device now points at work.
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = 7, network = home)
        assertEquals(listOf(listOf("10.0.0.4")), notifier.batches.map { b -> b.map { it.ip } })
    }

    @Test
    fun `a baseline never suppresses a device that first appears on a later sweep`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = 7, network = home)
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = 7, network = home)
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.5", MAC3)), networkId = 7, network = home)

        assertEquals(listOf(listOf("10.0.0.5")), notifier.batches.map { b -> b.map { it.ip } })
        assertEquals(1, alertCount())
    }
}
