package com.ventouxlabs.netlens.core.data.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ventouxlabs.netlens.core.data.NetLensDatabase
import com.ventouxlabs.netlens.core.data.model.DeviceAlertEntity
import com.ventouxlabs.netlens.core.data.model.DeviceAlertKind
import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.data.model.MergeKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeviceAlertsTest {
    private lateinit var db: NetLensDatabase
    private lateinit var devices: KnownDeviceDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), NetLensDatabase::class.java,
        ).build()
        devices = db.knownDeviceDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `cap uses insertion order even if the clock goes backward and rejects a deleted device`() = runBlocking {
        val id = insertDevice("10.0.0.1")
        repeat(KnownDeviceDao.ALERT_CAP + 2) { index ->
            assertTrue(devices.recordAlert(alert(id).copy(occurredAt = Long.MAX_VALUE - index)))
        }
        val alerts = devices.observeAlerts().first()
        assertEquals(KnownDeviceDao.ALERT_CAP, alerts.size)
        assertEquals(3L, alerts.last().id)
        assertEquals(KnownDeviceDao.ALERT_CAP.toLong() + 2, alerts.first().id)
        devices.delete(id)
        assertFalse(devices.recordAlert(alert(id)))
        assertTrue(devices.observeAlerts().first().isEmpty())
    }

    @Test
    fun `chained merges retain the alert snapshot and deletion removes it without the merge log`() = runBlocking {
        val first = insertDevice("10.0.0.1")
        val second = insertDevice("10.0.0.2")
        val third = insertDevice("10.0.0.3")
        val unrelated = insertDevice("10.0.0.4")
        val original = alert(first)
        devices.recordAlert(original)
        devices.recordAlert(alert(unrelated))
        val identity = db.deviceIdentityDao()
        assertTrue(identity.mergeDevices(second, first, false, MergeKind.USER))
        assertTrue(identity.mergeDevices(third, second, false, MergeKind.USER))
        assertTrue(devices.recordAlert(original.copy(occurredAt = 101)))
        assertEquals(third, devices.observeAlerts().first().first().deviceId)
        devices.deleteAllMergeLog()

        val moved = devices.observeAlerts().first().last()
        assertEquals(original.copy(id = moved.id, deviceId = third), moved)
        assertEquals(third, devices.deviceIdForAlert(moved.id))
        devices.delete(third)
        assertNull(devices.deviceIdForAlert(moved.id))
        assertEquals(unrelated, devices.observeAlerts().first().single().deviceId)
        devices.deleteAll()
        assertTrue(devices.observeAlerts().first().isEmpty())
    }

    private suspend fun insertDevice(ip: String): Long = devices.insertIfNew(
        KnownDeviceEntity(macAddress = null, hostname = null, ip = ip, vendor = null, firstSeen = 1, lastSeen = 1),
    )

    private fun alert(deviceId: Long) = DeviceAlertEntity(
        deviceId = deviceId, occurredAt = 100, kind = DeviceAlertKind.IDENTITY_CONFLICT,
        name = "Original name", ip = "10.0.0.1", vendor = "Original vendor",
    )
}
