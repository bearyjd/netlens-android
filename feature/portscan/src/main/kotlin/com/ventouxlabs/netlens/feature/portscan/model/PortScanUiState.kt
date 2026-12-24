package com.ventouxlabs.netlens.feature.portscan.model

import com.ventouxlabs.netlens.core.scan.model.PortResult
import com.ventouxlabs.netlens.core.ui.UiText

data class PortScanUiState(
    val host: String = "",
    val results: List<PortResult> = emptyList(),
    val isScanning: Boolean = false,
    val progress: Float = 0f,
    val openCount: Int = 0,
    val error: UiText? = null,
    /** Nothing was scanned: the target is on the local network, which Android blocks for this app. */
    val localNetworkBlocked: Boolean = false,
)
