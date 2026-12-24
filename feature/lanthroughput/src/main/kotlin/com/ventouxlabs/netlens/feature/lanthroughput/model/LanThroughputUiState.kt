package com.ventouxlabs.netlens.feature.lanthroughput.model

import com.ventouxlabs.netlens.core.iperf.RefusalReason
import com.ventouxlabs.netlens.core.iperf.ThroughputDirection

sealed interface RunState {
    data object Idle : RunState
    data object Running : RunState

    /** Cancel was requested; the native session is still unwinding. */
    data object Stopping : RunState
    data class Done(
        val direction: ThroughputDirection,
        val host: String,
        val megabitsPerSecond: Double,
        val bytes: Long,
        val seconds: Double,
    ) : RunState

    data object Cancelled : RunState
    data class Refused(val reason: RefusalReason) : RunState
    data object Busy : RunState

    /** The device's CPU architecture has no native library; the screen cannot run a test. */
    data object Unsupported : RunState

    /** [code] is iperf's local error number; the message is never shown because it is not localized. */
    data class Failed(val code: Int) : RunState
}

data class LanThroughputUiState(
    val host: String = "",
    val port: String = DEFAULT_PORT,
    val seconds: Int = DEFAULT_SECONDS,
    val direction: ThroughputDirection = ThroughputDirection.UPLOAD,
    val run: RunState = RunState.Idle,
    val supported: Boolean = true,
    val localNetworkBlocked: Boolean = false,
) {
    val inputsEnabled: Boolean get() = run !is RunState.Running && run !is RunState.Stopping

    companion object {
        const val DEFAULT_PORT = "5201"
        const val DEFAULT_SECONDS = 5
        val DURATIONS = listOf(5, 10, 30)
    }
}
