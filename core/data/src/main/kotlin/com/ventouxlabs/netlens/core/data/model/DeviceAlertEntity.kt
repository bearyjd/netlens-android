package com.ventouxlabs.netlens.core.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DeviceAlertKind { NEW_DEVICE, IDENTITY_CONFLICT }

@Entity(tableName = "device_alerts", indices = [Index("deviceId")])
data class DeviceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: Long,
    val occurredAt: Long,
    val kind: DeviceAlertKind,
    val name: String,
    val ip: String,
    val vendor: String?,
)
