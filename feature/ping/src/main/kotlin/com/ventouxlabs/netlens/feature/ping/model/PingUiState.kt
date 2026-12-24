package com.ventouxlabs.netlens.feature.ping.model

import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.core.data.preferences.PingTargetOptions
import com.ventouxlabs.netlens.core.ui.UiText

data class PingUiState(
    val host: String = "",
    val results: List<PingResult> = emptyList(),
    val summary: PingSummary? = null,
    val isPinging: Boolean = false,
    /** A continuous run that is still going but sending nothing. */
    val isPaused: Boolean = false,
    /** The pauses that fall within [results], oldest first. */
    val pauses: List<PingPause> = emptyList(),
    /** The run ended because one pause lasted too long. */
    val endedPausedTooLong: Boolean = false,
    val error: UiText? = null,
    val mode: PingMode = PingMode.FIXED,
    val totalSent: Int = 0,
    val totalReceived: Int = 0,
    val elapsedMs: Long = 0,
    val selectedCount: Int = 4,
    /** The choice on screen for the next run of a name. */
    val ipVersion: IpVersion = IpVersion.AUTOMATIC,
    val resultTarget: PingTargetOptions? = null,
    /** The choice the run on screen was started with. */
    val resultIpVersion: IpVersion = IpVersion.AUTOMATIC,
    /** The active VPN answers probes itself, so a reply does not prove anything is at the address. */
    val vpnAnswering: Boolean = false,
    /** [vpnAnswering] held at some point of this run, so its replies stay suspect and it is not saved. */
    val vpnAnsweredDuringRun: Boolean = false,
    /** Nothing was sent: the target is on the local network, which Android blocks for this app. */
    val localNetworkBlocked: Boolean = false,
)
