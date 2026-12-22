package com.ventouxlabs.netlens.feature.devices

import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.feature.devices.model.wakeMac
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WakeMacTest {
    private fun wakeMac(stored: String?) =
        KnownDeviceEntity(macAddress = stored, hostname = null, ip = "192.168.1.20", vendor = null).wakeMac()

    @Test
    fun `every stored spelling becomes the one the Wake-on-LAN route accepts`() {
        for (stored in listOf("aa:bb:cc:dd:ee:10", "AA-BB-CC-DD-EE-10", "aabb.ccdd.ee10", "aabbccddee10")) {
            assertEquals("AA:BB:CC:DD:EE:10", wakeMac(stored), stored)
        }
    }

    @Test
    fun `a missing, broken or group address offers no wake`() {
        for (stored in listOf(null, "", "junk", "aa:bb:cc", "00:00:00:00:00:00", "ff:ff:ff:ff:ff:ff", "01:00:5e:00:00:fb")) {
            assertNull(wakeMac(stored), "$stored")
        }
    }
}
