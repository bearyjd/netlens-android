package com.ventouxlabs.netlens.ui.home.latency

import com.ventouxlabs.netlens.core.network.IpVersion
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.LocalTargetAccess
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.ping.engine.Pinger
import com.ventouxlabs.netlens.feature.ping.engine.isValidPingHost
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.sqrt

@HiltViewModel
class LatencyMonitorViewModel @Inject constructor(
    private val pinger: Pinger,
    private val preferences: UserPreferencesRepository,
    private val interceptionDetector: ProbeInterceptionDetector,
    private val localTargets: LocalTargetAccess,
) : ViewModel() {

    private val _state = MutableStateFlow(LatencyMonitorState())
    val state: StateFlow<LatencyMonitorState> = _state.asStateFlow()

    private var pingJob: Job? = null
    private var currentPingHost: String? = null
    private val _isPaused = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            combine(
                preferences.latencyMonitorEnabled,
                // Also on the way out: earlier versions saved the typed spaces (issue #250).
                preferences.latencyMonitorHost.map(HostName::removeTypingSpaces),
                preferences.latencyAlertThresholdMs,
                _isPaused,
            ) { enabled, host, threshold, paused ->
                PingConfig(enabled, host, threshold, paused)
            }.collect { config ->
                _state.update {
                    it.copy(isEnabled = config.enabled, host = config.host, alertThresholdMs = config.threshold)
                }
                if (config.enabled && !config.paused) {
                    startPinging(config.host)
                } else {
                    stopPinging()
                }
            }
        }
    }

    private fun startPinging(host: String) {
        if (pingJob?.isActive == true && currentPingHost == host) return
        stopPinging()
        currentPingHost = host
        _state.update {
            it.copy(
                dataPoints = emptyList(),
                summary = null,
                error = null,
                vpnAnswering = false,
                localNetworkBlocked = false,
                isRunning = true,
            )
        }
        pingJob = viewModelScope.launch {
            // Resuming the screen restarts this too, so returning from Settings asks again.
            // A refused host is reported as such by the pinger itself.
            if (isValidPingHost(host) && localTargets.isBlocked(host, IpVersion.AUTOMATIC)) {
                _state.update { it.copy(localNetworkBlocked = true, isRunning = false) }
                return@launch
            }
            // Before the first reply, so that a fabricated figure is never shown. Resuming the
            // screen restarts this, which covers a VPN turned on while the app was left.
            checkInterception(host)
            val rechecks = launch {
                while (isActive) {
                    delay(VPN_RECHECK_INTERVAL_MS)
                    checkInterception(host)
                }
            }
            var replied = false
            pinger.pingContinuous(host)
                .catch { e ->
                    if (e is CancellationException) throw e
                    // Neither message is for display: the engine's and the system's are raw English.
                    val error = if (e is IllegalArgumentException) {
                        R.string.latency_error_invalid_host
                    } else {
                        R.string.latency_error_failed
                    }
                    _state.update { it.copy(error = UiText.Resource(error), isRunning = false) }
                }
                .onCompletion { cause ->
                    rechecks.cancel()
                    _state.update {
                        // A continuous ping that ends by itself has given up: an unresolvable name
                        // or an unreachable network exits without an exception. Not on cancellation.
                        val error = if (cause == null && !replied) {
                            it.error ?: UiText.Resource(R.string.latency_error_no_reply)
                        } else {
                            it.error
                        }
                        it.copy(isRunning = false, error = error)
                    }
                }
                .collect { result ->
                    if (!result.isTimeout) replied = true
                    val point = LatencyDataPoint(
                        timestampMs = System.currentTimeMillis(),
                        latencyMs = if (result.isTimeout) null else result.latencyMs,
                    )
                    _state.update { current ->
                        if (current.vpnAnswering) return@update current
                        val newPoints = (current.dataPoints + point)
                            .takeLast(LatencyMonitorState.MAX_DATA_POINTS)
                        current.copy(
                            dataPoints = newPoints,
                            summary = computeSummary(newPoints),
                            error = null,
                        )
                    }
                }
        }
    }

    /** Under a VPN that answers probes itself there is no latency to show, past or present. */
    private suspend fun checkInterception(host: String) {
        val intercepted = interceptionDetector.isIntercepted(host)
        _state.update {
            if (intercepted) {
                it.copy(vpnAnswering = true, dataPoints = emptyList(), summary = null)
            } else {
                it.copy(vpnAnswering = false)
            }
        }
    }

    private fun stopPinging() {
        pingJob?.cancel()
        pingJob = null
        currentPingHost = null
    }

    private fun computeSummary(points: List<LatencyDataPoint>): LatencySummary? {
        if (points.isEmpty()) return null
        val latencies = points.mapNotNull { it.latencyMs }
        if (latencies.isEmpty()) {
            return LatencySummary(0f, 0f, 0f, 0f, 100f, points.size, 0)
        }
        val min = latencies.min()
        val avg = latencies.average().toFloat()
        val max = latencies.max()
        val variance = latencies.map { (it - avg) * (it - avg) }.average()
        val jitter = sqrt(variance).toFloat()
        val loss = ((points.size - latencies.size).toFloat() / points.size) * 100f
        return LatencySummary(min, avg, max, jitter, loss, points.size, latencies.size)
    }

    fun onResume() {
        _isPaused.value = false
    }

    fun onPause() {
        _isPaused.value = true
    }

    fun toggleEnabled() {
        viewModelScope.launch {
            preferences.setLatencyMonitorEnabled(!_state.value.isEnabled)
        }
    }

    fun toggleExpanded() {
        _state.update { it.copy(isExpanded = !it.isExpanded) }
    }

    fun showConfig() {
        _state.update { it.copy(isConfiguring = true) }
    }

    fun dismissConfig() {
        _state.update { it.copy(isConfiguring = false) }
    }

    fun saveConfig(host: String, thresholdMs: Int) {
        viewModelScope.launch {
            preferences.setLatencyMonitorHost(HostName.removeTypingSpaces(host))
            preferences.setLatencyAlertThresholdMs(thresholdMs)
            _state.update { it.copy(isConfiguring = false) }
        }
    }

    override fun onCleared() {
        stopPinging()
        super.onCleared()
    }

    private companion object {
        /** Matches the re-check interval of a continuous run in the Ping tool. */
        const val VPN_RECHECK_INTERVAL_MS = 30_000L
    }
}

private data class PingConfig(
    val enabled: Boolean,
    val host: String,
    val threshold: Int,
    val paused: Boolean,
)
