package com.ventouxlabs.netlens.feature.ping.service

import kotlinx.coroutines.flow.StateFlow

interface PingServiceController {
    val stopRequested: StateFlow<Boolean>
    fun start(host: String)
    fun stop()
    fun requestStop()
    /** [vpnAnswered] replaces the loss figure, which replies faked by a VPN make meaningless. */
    fun updateNotification(host: String, sent: Int, lossPercent: Float, vpnAnswered: Boolean, paused: Boolean)
}
