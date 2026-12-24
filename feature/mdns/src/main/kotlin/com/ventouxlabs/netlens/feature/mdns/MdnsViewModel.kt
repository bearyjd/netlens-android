package com.ventouxlabs.netlens.feature.mdns

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.ventouxlabs.netlens.core.data.dao.MdnsHistoryDao
import com.ventouxlabs.netlens.core.data.model.MdnsHistoryEntry
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.LocalNetworkAccess
import com.ventouxlabs.netlens.feature.mdns.engine.MdnsScanner
import com.ventouxlabs.netlens.feature.mdns.model.MdnsUiState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import com.ventouxlabs.netlens.feature.mdns.model.MdnsService

@HiltViewModel
class MdnsViewModel @Inject constructor(
    private val mdnsScanner: MdnsScanner,
    private val mdnsHistoryDao: MdnsHistoryDao,
    private val localNetworkAccess: LocalNetworkAccess,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MdnsUiState())
    val uiState: StateFlow<MdnsUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    fun startScan() {
        if (_uiState.value.isScanning) return
        // Before any discovery: with access off, Android opens a device picker for every service type.
        if (localNetworkAccess.isDenied()) {
            _uiState.update { it.copy(localNetworkBlocked = true, error = null) }
            return
        }

        _uiState.update {
            it.copy(
                services = emptyList(),
                isScanning = true,
                error = null,
                localNetworkBlocked = false,
            )
        }

        scanJob = viewModelScope.launch {
            COMMON_SERVICE_TYPES.forEach { serviceType ->
                launch {
                    mdnsScanner.discoverServices(serviceType)
                        .catch { e ->
                            // Reset isScanning so the `if (isScanning) return` guard in
                            // startScan() doesn't permanently block retry after a failure.
                            _uiState.update { state ->
                                state.copy(
                                    error = e.message ?: "Discovery failed",
                                    isScanning = false,
                                )
                            }
                        }
                        .collect { advertised ->
                            val service = advertised.flattened()
                            _uiState.update { state ->
                                val isDuplicate = state.services.any { it.id == service.id }
                                if (isDuplicate) {
                                    state
                                } else {
                                    state.copy(services = state.services + service)
                                }
                            }
                        }
                }
            }
        }
    }

    // Names, hosts and TXT attributes are chosen by the advertising device. Flattened once, here,
    // so the screen, the shared text and History all get the same safe values. See DisplayText.
    private fun MdnsService.flattened(): MdnsService {
        val safeAttributes = LinkedHashMap<String, String>()
        attributes.forEach { (key, value) ->
            var safeKey = clean(key)
            while (safeKey in safeAttributes) safeKey += "'"
            safeAttributes[safeKey] = clean(value)
        }
        return copy(
            serviceName = clean(serviceName),
            serviceType = clean(serviceType),
            host = DisplayText.flatten(host),
            attributes = safeAttributes,
        )
    }

    private fun clean(value: String): String = DisplayText.flatten(value).orEmpty()

    fun buildExportText(): String {
        val current = _uiState.value
        val sb = StringBuilder()
        sb.appendLine("mDNS Browser:")
        sb.appendLine("Services found: ${current.services.size}")
        current.services.forEach { s ->
            sb.appendLine("${s.serviceName} (${s.serviceType})")
            s.host?.let { sb.appendLine("  Host: $it:${s.port}") }
            s.attributes.forEach { (k, v) -> sb.appendLine("  $k=$v") }
        }
        return sb.toString().trimEnd()
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(isScanning = false) }
        // Asked again before saving: a list gathered with access off is missing devices.
        if (localNetworkAccess.isDenied()) {
            _uiState.update { it.copy(localNetworkBlocked = true) }
            return
        }
        viewModelScope.launch { saveToHistory() }
    }

    /** Re-reads access once the user is back from Settings. Only a start or stop can bring the notice up. */
    fun refreshLocalNetworkAccess() {
        if (localNetworkAccess.isDenied()) return
        _uiState.update { it.copy(localNetworkBlocked = false) }
    }

    private suspend fun saveToHistory() {
        val services = _uiState.value.services
        if (services.isEmpty()) return
        val servicesJson = Json.encodeToString(
            services.map { svc ->
                mapOf(
                    "name" to svc.serviceName,
                    "type" to svc.serviceType,
                    "host" to (svc.host ?: ""),
                    "port" to svc.port.toString(),
                )
            },
        )
        mdnsHistoryDao.insert(
            MdnsHistoryEntry(
                serviceCount = services.size,
                servicesJson = servicesJson,
            ),
        )
    }

    companion object {
        private val COMMON_SERVICE_TYPES = listOf(
            "_http._tcp.",
            "_https._tcp.",
            "_workstation._tcp.",
            "_ssh._tcp.",
            "_smb._tcp.",
            "_printer._tcp.",
            "_ipp._tcp.",
            "_airplay._tcp.",
        )
    }
}
