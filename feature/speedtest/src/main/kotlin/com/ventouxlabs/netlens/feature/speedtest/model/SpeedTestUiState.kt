package com.ventouxlabs.netlens.feature.speedtest.model

data class SpeedTestUiState(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val downloadMbps: Float = 0f,
    val uploadMbps: Float = 0f,
    /** Null until measured, and for a whole run when [vpnAnswering]. */
    val latencyMs: Long? = null,
    val progress: Float = 0f,
    val error: String? = null,
    val isRunning: Boolean = false,
    val showMeteredWarning: Boolean = false,
    /** A VPN answers connections itself, so this run measures no latency. */
    val vpnAnswering: Boolean = false,
)
