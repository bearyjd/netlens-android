package com.ventouxlabs.netlens.feature.lanscan.model

import com.ventouxlabs.netlens.core.scan.model.LanDevice
import com.ventouxlabs.netlens.core.scan.model.PortResult

data class HostDetailState(
    val device: LanDevice,
    val portResults: List<PortResult> = emptyList(),
    val enrichedResults: List<HostPortResult> = emptyList(),
    val isScanning: Boolean = false,
    val progress: Float = 0f,
    val openCount: Int = 0,
    val enrichedType: String? = null,
    val enrichedOs: String? = null,
    val enrichedTypeConfidence: Int = 0,
    val enrichedOsConfidence: Int = 0,
    val fingerprintEvidence: List<String> = emptyList(),
    val error: String? = null,
    /** The port scan did not run: the active VPN would have reported ports that are not open. */
    val blockedByVpn: Boolean = false,
    /** The latest port scan did not run or was dropped: Android blocks the local network, so every port would look closed. */
    val localNetworkBlocked: Boolean = false,
    /** Set with [localNetworkBlocked] and kept once access returns, so the scan can be retried. */
    val canRetry: Boolean = false,
)
