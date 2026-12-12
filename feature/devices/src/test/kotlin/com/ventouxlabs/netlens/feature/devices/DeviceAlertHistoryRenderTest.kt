package com.ventouxlabs.netlens.feature.devices

import app.cash.paparazzi.Paparazzi
import com.ventouxlabs.netlens.core.data.model.DeviceAlertEntity
import com.ventouxlabs.netlens.core.data.model.DeviceAlertKind
import org.junit.Rule
import org.junit.Test

class DeviceAlertHistoryRenderTest {
    @get:Rule
    val paparazzi = Paparazzi()

    @Test
    fun `empty history composes`() {
        paparazzi.snapshot { DeviceAlertHistoryContent(emptyList(), onOpenDevice = {}) }
    }

    @Test
    fun `two alerts for one surviving device compose together`() {
        val discovery = DeviceAlertEntity(
            id = 1L,
            deviceId = 1L,
            occurredAt = 100L,
            kind = DeviceAlertKind.NEW_DEVICE,
            name = "Router",
            ip = "10.0.0.1",
            vendor = null,
        )
        val conflict = discovery.copy(
            id = 2L, kind = DeviceAlertKind.IDENTITY_CONFLICT, name = "Another\nname", ip = "10.0.0.2",
        )
        paparazzi.snapshot { DeviceAlertHistoryContent(listOf(conflict, discovery), onOpenDevice = {}) }
    }
}
