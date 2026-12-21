package com.ventouxlabs.netlens.feature.wifi

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.network.DisplayText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
            // A refused request answers at once. Without a floor, the running state is never drawn
            // and retrying from a failed screen looks like it did nothing.
            val minimumRunning = launch { delay(MIN_RUNNING_MS) }
            wifiScanner.scan()
                .catch {
                    minimumRunning.join()
                    onScanError()
                }
                .collect { snapshot ->
                    minimumRunning.join()
                    onSnapshot(snapshot)
                }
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

    fun buildExportText(labels: WifiExportLabels): String {
        val current = _state.value
        val sb = StringBuilder()
        sb.appendLine(labels.heading)

        current.connectedInfo?.let { info ->
            sb.appendLine(
                labels.connected.format(
                    exportSsid(info.ssid, labels),
                    info.rssi.toString(),
                    info.linkSpeedMbps.toString(),
                ),
            )
        }

        sb.appendLine(labels.networksFound.format(current.networks.size.toString()))
        if (current.networks.isNotEmpty()) {
            val captured = current.capturedAtMs?.let {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(it))
            } ?: labels.timeUnknown
            sb.appendLine(labels.captured.format(captured))
            if (current.showsEarlierResults) {
                sb.appendLine(labels.earlierResults)
            }
        }

        val grouped = current.networks.groupBy { ChannelCalculator.bandForFrequency(it.frequency) }

        listOf(WifiBand.TWO_GHZ, WifiBand.FIVE_GHZ, WifiBand.SIX_GHZ).forEach { band ->
            val nets = grouped[band] ?: return@forEach
            sb.appendLine(labels.bandHeading.format(band.label))
            nets.sortedByDescending { it.level }.forEach { n ->
                sb.appendLine(
                    labels.network.format(
                        exportSsid(n.ssid, labels),
                        n.channelNumber.toString(),
                        n.level.toString(),
                        n.security,
                    ),
                )
            }
        }

        return sb.toString().trimEnd()
    }

    /** SSIDs are chosen by whoever runs the access point, so they must not forge export rows. */
    private fun exportSsid(ssid: String, labels: WifiExportLabels): String =
        DisplayText.flatten(ssid)?.let { "\u2068$it\u2069" } ?: labels.hiddenSsid

    override fun onCleared() {
        super.onCleared()
        scanJob?.cancel()
    }

    internal companion object {
        /** Shortest time a requested refresh stays in the running state. */
        const val MIN_RUNNING_MS = 600L
    }
}
