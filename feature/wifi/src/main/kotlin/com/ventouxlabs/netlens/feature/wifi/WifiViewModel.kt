package com.ventouxlabs.netlens.feature.wifi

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
import com.ventouxlabs.netlens.feature.wifi.engine.ChannelCalculator
import com.ventouxlabs.netlens.feature.wifi.engine.WifiScanner
import com.ventouxlabs.netlens.feature.wifi.model.RefreshStatus
import com.ventouxlabs.netlens.feature.wifi.model.WifiBand
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import com.ventouxlabs.netlens.feature.wifi.model.WifiScanSnapshot
import com.ventouxlabs.netlens.feature.wifi.model.WifiTab
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class WifiViewModel @Inject constructor(
    private val wifiScanner: WifiScanner,
) : ViewModel() {

    private val _state = MutableStateFlow(WifiUiState())
    val state: StateFlow<WifiUiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    fun startScan() {
        if (_state.value.isScanning) return
        if (!_state.value.permissionGranted) return

        _state.update {
            it.copy(refreshStatus = RefreshStatus.RUNNING, refreshId = it.refreshId + 1)
        }

        viewModelScope.launch {
            wifiScanner.observeConnected()
                .catch { /* ignore connected info errors */ }
                .collect { info ->
                    _state.update { it.copy(connectedInfo = info) }
                }
        }

        // The previous collection is still listening for platform scans; keep only one receiver.
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            wifiScanner.scan()
                .catch { onScanError() }
                .collect(::onSnapshot)
        }
    }

    private fun onSnapshot(snapshot: WifiScanSnapshot) {
        _state.update { current ->
            val adopted = current.copy(
                networks = snapshot.networks.sortedByDescending { it.level },
                capturedAtMs = snapshot.capturedAtMs,
            )
            when {
                snapshot.refreshed -> adopted.copy(refreshStatus = RefreshStatus.SUCCEEDED)
                // A failed scan nobody here asked for says nothing about the refresh on screen.
                !current.isScanning -> current
                // Cached results already on screen keep their original capture time.
                current.networks.isNotEmpty() -> current.copy(refreshStatus = RefreshStatus.FAILED)
                else -> adopted.copy(refreshStatus = RefreshStatus.FAILED)
            }
        }
    }

    private fun onScanError() {
        _state.update {
            if (it.isScanning) it.copy(refreshStatus = RefreshStatus.FAILED) else it
        }
    }

    fun onBandSelected(band: WifiBand) {
        _state.update { it.copy(selectedBand = band) }
    }

    fun onTabSelected(tab: WifiTab) {
        _state.update { it.copy(selectedTab = tab) }
    }

    fun onPermissionResult(granted: Boolean) {
        _state.update { it.copy(permissionGranted = granted) }
        if (granted) {
            startScan()
        }
    }

    fun filteredNetworks(): List<WifiNetwork> {
        val state = _state.value
        return when (state.selectedBand) {
            WifiBand.ALL -> state.networks
            else -> state.networks.filter {
                ChannelCalculator.bandForFrequency(it.frequency) == state.selectedBand
            }
        }
    }

    fun buildExportText(): String {
        val current = _state.value
        val sb = StringBuilder()
        sb.appendLine("WiFi Analyzer Results:")

        current.connectedInfo?.let { info ->
            sb.appendLine("Connected: ${info.ssid} (${info.rssi}dBm, ${info.linkSpeedMbps}Mbps)")
        }

        sb.appendLine("Networks found: ${current.networks.size}")
        if (current.networks.isNotEmpty()) {
            val captured = current.capturedAtMs?.let {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(it))
            } ?: "time unknown"
            sb.appendLine("Captured: $captured")
            if (current.showsEarlierResults) {
                sb.appendLine("Earlier results: no successful refresh since they were captured")
            }
        }

        val grouped = current.networks.groupBy { ChannelCalculator.bandForFrequency(it.frequency) }

        grouped[WifiBand.TWO_GHZ]?.let { nets ->
            sb.appendLine("--- 2.4 GHz ---")
            nets.sortedByDescending { it.level }.forEach { n ->
                sb.appendLine("${n.ssid.ifEmpty { "(hidden)" }}  Ch ${n.channelNumber}  ${n.level}dBm  ${n.security}")
            }
        }

        grouped[WifiBand.FIVE_GHZ]?.let { nets ->
            sb.appendLine("--- 5 GHz ---")
            nets.sortedByDescending { it.level }.forEach { n ->
                sb.appendLine("${n.ssid.ifEmpty { "(hidden)" }}  Ch ${n.channelNumber}  ${n.level}dBm  ${n.security}")
            }
        }

        grouped[WifiBand.SIX_GHZ]?.let { nets ->
            sb.appendLine("--- 6 GHz ---")
            nets.sortedByDescending { it.level }.forEach { n ->
                sb.appendLine("${n.ssid.ifEmpty { "(hidden)" }}  Ch ${n.channelNumber}  ${n.level}dBm  ${n.security}")
            }
        }

        return sb.toString().trimEnd()
    }

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
    }
}
