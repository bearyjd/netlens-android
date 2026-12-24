package com.ventouxlabs.netlens.feature.wol

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.ventouxlabs.netlens.core.data.dao.WolHistoryDao
import com.ventouxlabs.netlens.core.data.dao.WolTargetDao
import com.ventouxlabs.netlens.core.data.model.WolHistoryEntry
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.core.network.LocalNetworkAccess
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.wol.engine.WolSender
import com.ventouxlabs.netlens.feature.wol.engine.isValidBroadcastIp
import com.ventouxlabs.netlens.feature.wol.engine.isValidWolPort
import com.ventouxlabs.netlens.feature.wol.model.WolUiState
import javax.inject.Inject

@HiltViewModel
class WolViewModel @Inject constructor(
    private val wolSender: WolSender,
    private val wolTargetDao: WolTargetDao,
    private val wolHistoryDao: WolHistoryDao,
    private val savedState: SavedStateHandle,
    private val localNetworkAccess: LocalNetworkAccess,
) : ViewModel() {

    private val _state = MutableStateFlow(
        WolUiState(
            macInput = savedState[KEY_MAC] ?: "",
            broadcastIp = savedState[KEY_BROADCAST] ?: DEFAULT_BROADCAST,
        ),
    )
    val state: StateFlow<WolUiState> = _state.asStateFlow()

    init {
        wolTargetDao.getAll()
            .onEach { targets -> _state.update { it.copy(savedTargets = targets) } }
            .launchIn(viewModelScope)
    }

    fun onMacInputChanged(mac: String) {
        val formatted = formatMac(mac)
        // Saved too: after process death the prefill below is not applied again, so the field has to
        // come back by itself.
        savedState[KEY_MAC] = formatted
        _state.update { it.copy(macInput = formatted) }
    }

    /**
     * Fills the quick-send MAC from another tool's "Wake" action. It never sends.
     *
     * Applied once per distinct value, and that record is saved state, so neither a recreated screen
     * nor a restored navigation argument overwrites what the user typed since. Same rule and reasons
     * as `PortScanViewModel.prefillHost`.
     *
     * @param broadcastIp the address a wake in History was sent to. Without one the field goes back to
     * the default, so a newly filled device never keeps the address of the one before it.
     * @return whether the field was filled, so the screen brings it into view only then.
     */
    fun prefillMac(mac: String, broadcastIp: String? = null): Boolean {
        val source = listOfNotNull(mac, broadcastIp).joinToString("|")
        if (savedState.get<String>(KEY_PREFILLED_FOR) == source) return false
        savedState[KEY_PREFILLED_FOR] = source
        onMacInputChanged(mac)
        onBroadcastIpChanged(broadcastIp ?: DEFAULT_BROADCAST)
        return true
    }

    fun onBroadcastIpChanged(ip: String) {
        savedState[KEY_BROADCAST] = ip
        _state.update { it.copy(broadcastIp = ip) }
    }

    fun onPortChanged(port: Int) {
        _state.update { it.copy(port = port) }
    }

    /** Every send ends here, so this is where a blocked local network stops them all. */
    fun sendWol(macAddress: String, broadcastIp: String, port: Int) {
        if (localNetworkAccess.isDenied()) {
            _state.update { it.copy(localNetworkBlocked = true, lastSentStatus = null, error = null) }
            return
        }
        _state.update { it.copy(localNetworkBlocked = false) }
        viewModelScope.launch {
            wolSender.sendMagicPacket(macAddress, broadcastIp, port)
                .onSuccess {
                    saveToHistory(macAddress, broadcastIp)
                    _state.update { it.copy(lastSentStatus = UiText.Resource(R.string.wol_status_sent, listOf(macAddress))) }
                    delay(SNACKBAR_DURATION_MS)
                    _state.update { it.copy(lastSentStatus = null) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(error = UiText.of(error.message, R.string.wol_error_send_failed))
                    }
                }
        }
    }

    fun sendWolToTarget(target: WolTarget) {
        sendWol(target.macAddress, target.broadcastIp, target.port)
    }

    /** Re-reads access once the user is back from Settings. Only a send can bring the notice up. */
    fun refreshLocalNetworkAccess() {
        if (localNetworkAccess.isDenied()) return
        _state.update { it.copy(localNetworkBlocked = false) }
    }

    /** A new target starts from the Quick Send address and port, shown so they can be changed. */
    fun showAddDialog() {
        _state.update {
            it.copy(
                showAddDialog = true,
                addLabel = "",
                addMac = "",
                addBroadcastIp = it.broadcastIp,
                addPort = it.port.toString(),
                editingTarget = null,
            )
        }
    }

    fun hideAddDialog() {
        _state.update {
            it.copy(
                showAddDialog = false,
                addLabel = "",
                addMac = "",
                addBroadcastIp = "",
                addPort = "",
                editingTarget = null,
            )
        }
    }

    fun onAddLabelChanged(label: String) {
        _state.update { it.copy(addLabel = label) }
    }

    fun onAddMacChanged(mac: String) {
        _state.update { it.copy(addMac = formatMac(mac)) }
    }

    fun onAddBroadcastIpChanged(ip: String) {
        _state.update { it.copy(addBroadcastIp = ip) }
    }

    fun onAddPortChanged(port: String) {
        _state.update { it.copy(addPort = port) }
    }

    fun editTarget(target: WolTarget) {
        _state.update {
            it.copy(
                showAddDialog = true,
                addLabel = target.label,
                addMac = target.macAddress,
                addBroadcastIp = target.broadcastIp,
                addPort = target.port.toString(),
                editingTarget = target,
            )
        }
    }

    fun saveTarget(label: String, macAddress: String, broadcastIp: String, port: Int) {
        if (!isValidBroadcastIp(broadcastIp) || !isValidWolPort(port)) return
        viewModelScope.launch {
            runCatching {
                wolTargetDao.insert(
                    WolTarget(
                        label = label,
                        macAddress = macAddress,
                        broadcastIp = broadcastIp,
                        port = port,
                    ),
                )
            }.onFailure { error ->
                _state.update { it.copy(error = UiText.of(error.message, R.string.wol_error_save_failed)) }
            }
            hideAddDialog()
        }
    }

    fun updateTarget(label: String, macAddress: String, broadcastIp: String, port: Int) {
        if (!isValidBroadcastIp(broadcastIp) || !isValidWolPort(port)) return
        val target = _state.value.editingTarget ?: return
        viewModelScope.launch {
            runCatching {
                wolTargetDao.update(
                    target.copy(
                        label = label,
                        macAddress = macAddress,
                        broadcastIp = broadcastIp,
                        port = port,
                    ),
                )
            }.onFailure { error ->
                _state.update { it.copy(error = UiText.of(error.message, R.string.wol_error_update_failed)) }
            }
            hideAddDialog()
        }
    }

    fun deleteTarget(target: WolTarget) {
        viewModelScope.launch {
            runCatching {
                wolTargetDao.delete(target)
            }.onFailure { error ->
                _state.update { it.copy(error = UiText.of(error.message, R.string.wol_error_delete_failed)) }
            }
        }
    }

    fun clearError() {
        _state.update { it.copy(error = null) }
    }

    fun clearStatus() {
        _state.update { it.copy(lastSentStatus = null) }
    }

    private suspend fun saveToHistory(macAddress: String, broadcastIp: String) {
        val label = _state.value.savedTargets
            .firstOrNull { it.macAddress.equals(macAddress, ignoreCase = true) }
            ?.label
        wolHistoryDao.insert(
            WolHistoryEntry(
                mac = macAddress,
                label = label,
                broadcastIp = broadcastIp,
            ),
        )
    }

    private fun formatMac(input: String): String {
        // Strip everything except hex digits, limit to 12 chars
        val digits = input.filter { it.isLetterOrDigit() }.uppercase().take(12)
        // Re-insert colons after every 2 hex digits
        return digits.chunked(2).joinToString(":")
    }

    private companion object {
        const val SNACKBAR_DURATION_MS = 3_000L
        const val DEFAULT_BROADCAST = "255.255.255.255"
        const val KEY_MAC = "mac"
        // Not "broadcast": the route's arguments share this saved state, and that one is blank by default.
        const val KEY_BROADCAST = "broadcastInput"
        const val KEY_PREFILLED_FOR = "prefilledFor"
    }
}
