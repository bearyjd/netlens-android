package com.ventouxlabs.netlens.core.scan.testing

import com.ventouxlabs.netlens.core.data.model.KnownDeviceEntity
import com.ventouxlabs.netlens.core.scan.NewDeviceNotifier

/**
 * Shared [NewDeviceNotifier] fake. [batches] has one entry per `notifyNew` call (the repository
 * makes at most one per scan), [notified] is every device of every batch in order.
 */
class RecordingNewDeviceNotifier : NewDeviceNotifier {
    val batches = mutableListOf<List<KnownDeviceEntity>>()
    val notified = mutableListOf<KnownDeviceEntity>()
    override fun createChannel() {}
    override fun notifyNew(devices: List<KnownDeviceEntity>) {
        batches.add(devices.toList())
        notified.addAll(devices)
    }
}
