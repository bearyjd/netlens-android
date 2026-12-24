package com.ventouxlabs.netlens.feature.wol.model

import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.wol.engine.isValidBroadcastIp
import com.ventouxlabs.netlens.feature.wol.engine.isValidWolPort

data class WolUiState(
    val savedTargets: List<WolTarget> = emptyList(),
    val macInput: String = "",
    val broadcastIp: String = "255.255.255.255",
    val port: Int = 9,
    val lastSentStatus: UiText? = null,
    val showAddDialog: Boolean = false,
    val addLabel: String = "",
    val addMac: String = "",
    val addBroadcastIp: String = "",
    /** Text, not a number, so the field can be emptied and typed again. */
    val addPort: String = "",
    val editingTarget: WolTarget? = null,
    val error: UiText? = null,
    val localNetworkBlocked: Boolean = false,
) {
    val isAddBroadcastIpValid: Boolean get() = isValidBroadcastIp(addBroadcastIp)
    val isAddPortValid: Boolean get() = addPort.toIntOrNull()?.let(::isValidWolPort) == true
}
