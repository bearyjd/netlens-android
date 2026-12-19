package com.ventouxlabs.netlens.core.scan.inventory

import com.ventouxlabs.netlens.core.data.model.DeviceAlertKind
import com.ventouxlabs.netlens.core.scan.identity.IdentityHarness
import com.ventouxlabs.netlens.core.scan.identity.MAC1
import com.ventouxlabs.netlens.core.scan.identity.MAC1_ID
import com.ventouxlabs.netlens.core.scan.identity.MAC2
import com.ventouxlabs.netlens.core.scan.identity.MAC3
import com.ventouxlabs.netlens.core.scan.identity.lan
import com.ventouxlabs.netlens.core.scan.identity.udn
import com.ventouxlabs.netlens.core.scan.identity.universalMac
import com.ventouxlabs.netlens.core.scan.testing.RecordingNewDeviceNotifier
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** One scan makes at most one notifyNew call, holding exactly the rows that get an alert row. */
class InventoryGroupedNotifyTest {
    private val h = IdentityHarness()
    private val notifier = RecordingNewDeviceNotifier()
    private val repo = h.fakes.repository(notifier, autoMerge = true)

    @Test
    fun `several new devices in one scan are one batch and one alert row each`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2), lan("10.0.0.5", MAC3)), networkId = null)

        assertEquals(1, notifier.batches.size)
        assertEquals(setOf("10.0.0.3", "10.0.0.4", "10.0.0.5"), notifier.batches.single().map { it.ip }.toSet())
        assertEquals(3, h.known.observeAlerts().first().size)
        assertEquals(h.known.allDevices.map { it.id }.toSet(), notifier.batches.single().map { it.id }.toSet())
    }

    @Test
    fun `a notifier that throws does not fail the scan or lose the alert rows`() = runTest {
        val throwing = object : com.ventouxlabs.netlens.core.scan.NewDeviceNotifier {
            override fun createChannel() {}
            override fun notifyNew(devices: List<com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity>) = throw IllegalStateException("boom")
        }
        val r = h.fakes.repository(throwing, autoMerge = true)

        r.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null)

        assertEquals(1, h.known.observeAlerts().first().size)
    }

    @Test
    fun `cancellation raised by the notifier still propagates`() = runTest {
        val cancelling = object : com.ventouxlabs.netlens.core.scan.NewDeviceNotifier {
            override fun createChannel() {}
            override fun notifyNew(devices: List<com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity>) =
                throw kotlinx.coroutines.CancellationException("cancelled")
        }
        val r = h.fakes.repository(cancelling, autoMerge = true)

        org.junit.jupiter.api.Assertions.assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            kotlinx.coroutines.runBlocking { r.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null) }
        }
    }

    @Test
    fun `exactly one new device is a batch of that one device`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null)

        assertEquals(1, notifier.batches.size)
        assertEquals("10.0.0.3", notifier.batches.single().single().ip)
        assertEquals(1, h.known.observeAlerts().first().size)
    }

    @Test
    fun `a re-seen device notifies nothing and a scan with nothing new makes no call`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null)
        notifier.batches.clear()

        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null)

        assertEquals(0, notifier.batches.size)
    }

    @Test
    fun `only the genuinely new device of a mixed scan is batched`() = runTest {
        repo.persistScan(listOf(lan("10.0.0.3", MAC1)), networkId = null)
        notifier.batches.clear()

        repo.persistScan(listOf(lan("10.0.0.3", MAC1), lan("10.0.0.4", MAC2)), networkId = null)

        assertEquals(listOf(listOf("10.0.0.4")), notifier.batches.map { b -> b.map { it.ip } })
    }

    @Test
    fun `a merge notifies nothing`() = runTest {
        h.seedRow(101, "10.0.0.1", ids = listOf(udn("uuid:a", proven = true)), firstSeen = 10)
        h.seedRow(102, "10.0.0.2", ids = listOf(universalMac(MAC1_ID)), mac = MAC1, firstSeen = 5)

        repo.persistScan(listOf(lan("10.0.0.9", MAC1, udn("uuid:a", proven = true))), networkId = null)

        assertEquals(0, notifier.batches.size)
    }

    @Test
    fun `new identifier-conflict rows join the same single batch as new devices`() = runTest {
        h.seedRow(101, "10.0.0.10", ids = listOf(universalMac(MAC1_ID), udn("uuid:x")), mac = MAC1)

        repo.persistScan(
            listOf(lan("10.0.0.10", MAC1, udn("uuid:x")), lan("10.0.0.20", null, udn("uuid:x")), lan("10.0.0.30", MAC2)),
            networkId = null,
        )

        assertEquals(1, notifier.batches.size)
        assertEquals(setOf("10.0.0.20", "10.0.0.30"), notifier.batches.single().map { it.ip }.toSet())
        val kinds = h.known.observeAlerts().first().map { it.kind }
        assertEquals(setOf(DeviceAlertKind.IDENTITY_CONFLICT, DeviceAlertKind.NEW_DEVICE), kinds.toSet())
        assertEquals(2, kinds.size)
    }
}
