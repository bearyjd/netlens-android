package com.ventouxlabs.netlens.feature.traceroute

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.core.data.dao.TracerouteHistoryDao
import com.ventouxlabs.netlens.core.data.model.TracerouteHistoryEntry
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.fakesPingReplies
import com.ventouxlabs.netlens.feature.traceroute.engine.AnomalyDetector
import com.ventouxlabs.netlens.feature.traceroute.engine.HopGeolocator
import com.ventouxlabs.netlens.feature.traceroute.engine.PingFailedException
import com.ventouxlabs.netlens.feature.traceroute.engine.Tracer
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteUiState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

@HiltViewModel
class TracerouteViewModel @Inject constructor(
    private val tracer: Tracer,
    private val tracerouteHistoryDao: TracerouteHistoryDao,
    private val hopGeolocator: HopGeolocator,
    private val interceptionDetector: ProbeInterceptionDetector,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    // Initial host handed to the screen, then the host field, once a saved target was opened.
    private val restored = savedState.get<ArrayList<String>>(OPENED_TARGET)
    private var initialHost = restored?.get(0)
    private val _state = MutableStateFlow(TracerouteUiState(host = restored?.get(1).orEmpty()))
    val state: StateFlow<TracerouteUiState> = _state.asStateFlow()

    private var traceJob: Job? = null
    private var currentRun = 0

    /** The screen re-applies its initial host on recreation; that must not undo an opened target. */
    fun applyInitialHost(host: String) {
        if (host == initialHost && savedState.contains(OPENED_TARGET)) return
        initialHost = host
        onHostChange(host)
    }

    /** Fills in a saved target without running it. False while a trace is still being worked on. */
    fun openTarget(host: String): Boolean {
        if (_state.value.isBusy) return false
        _state.value = TracerouteUiState(host = host)
        rememberOpenedTarget()
        return true
    }

    fun onHostChange(host: String) {
        _state.update { it.copy(host = host) }
        if (savedState.contains(OPENED_TARGET)) rememberOpenedTarget()
    }

    private fun rememberOpenedTarget() {
        savedState[OPENED_TARGET] = arrayListOf(initialHost.orEmpty(), _state.value.host)
    }

    fun startTrace(typedHost: String) {
        val host = HostName.removeTypingSpaces(typedHost)
        if (host != typedHost) onHostChange(host)
        traceJob?.cancel()
        _state.update {
            it.copy(
                isTracing = true,
                isBusy = true,
                isGeoLoading = false,
                hops = emptyList(),
                error = null,
                pingFailed = false,
                vpnAnswering = false,
                completedHost = null,
            )
        }

        val run = ++currentRun
        traceJob = viewModelScope.launch {
            var failed = false
            try {
                if (answeredByVpn(host)) {
                    showVpnAnswering()
                    return@launch
                }
                tracer.trace(host)
                    .catch { e ->
                        // A blocking ping can fail after the trace was stopped or replaced.
                        if (!currentCoroutineContext().isActive) return@catch
                        failed = true
                        _state.update {
                            if (e is PingFailedException) {
                                it.copy(isTracing = false, pingFailed = true)
                            } else {
                                it.copy(isTracing = false, error = e.message ?: "Traceroute failed")
                            }
                        }
                    }
                    .onCompletion { cause ->
                        if (!currentCoroutineContext().isActive) return@onCompletion
                        // Read now: a new trace replaces the state while the check below runs.
                        val hops = _state.value.hops
                        if (cause != null || hops.isEmpty()) {
                            if (run == currentRun) _state.update { it.copy(isTracing = false) }
                            return@onCompletion
                        }
                        // Still tracing until the verdict: the check below can take the hops away.
                        // The check can take seconds, and a finished run is saved even if the
                        // screen is left or another trace starts meanwhile.
                        val discarded = withContext(NonCancellable) {
                            // Checked again because a VPN turned on during the trace answers the
                            // next probe itself, which reads as arrival.
                            val answered = answeredByVpn(host)
                            if (answered) {
                                if (run == currentRun) showVpnAnswering()
                            } else {
                                if (!failed && run == currentRun) _state.update { it.copy(completedHost = host) }
                                // Saved first: a new trace or leaving the screen cancels the
                                // lookup, and History records nothing that the lookup adds.
                                saveToHistory(host, hops)
                            }
                            if (run == currentRun) _state.update { it.copy(isTracing = false) }
                            answered
                        }
                        currentCoroutineContext().ensureActive()
                        if (!discarded) enrichWithGeolocation()
                    }
                    .collect { hop ->
                        _state.update { current ->
                            current.copy(hops = current.hops + hop)
                        }
                    }
            } finally {
                // A cancelled run can end after its successor has started.
                if (run == currentRun) _state.update { it.copy(isTracing = false, isBusy = false) }
            }
        }
    }

    fun stopTrace() {
        traceJob?.cancel()
        _state.update { it.copy(isTracing = false) }
    }

    /**
     * A VPN that answers probes itself makes the first hop look like the destination, so nothing
     * traced under one is shown, looked up or saved. True when that is the case for [host].
     */
    private suspend fun answeredByVpn(host: String): Boolean =
        interceptionDetector.isIntercepted(host) ||
            interceptionDetector.fakesPingReplies(host, tracer::replies)

    private fun showVpnAnswering() {
        _state.update { it.copy(isTracing = false, hops = emptyList(), vpnAnswering = true) }
    }

    private suspend fun enrichWithGeolocation() {
        val hops = _state.value.hops
        if (hops.isEmpty()) return

        _state.update { it.copy(isGeoLoading = true) }

        try {
            val ips = hops.map { it.ip }
            val locations = hopGeolocator.lookupAll(ips)

            val enrichedHops = hops.map { hop ->
                val loc = hop.ip?.let { locations[it] }
                hop.copy(location = loc)
            }

            val anomalies = AnomalyDetector.detect(enrichedHops)
            val finalHops = enrichedHops.mapIndexed { index, hop ->
                hop.copy(anomalies = anomalies[index])
            }

            _state.update { it.copy(hops = finalHops, isGeoLoading = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(isGeoLoading = false) }
        }
    }

    private suspend fun saveToHistory(host: String, hops: List<TracerouteHop>) {
        val hopsJson = Json.encodeToString(
            hops.map { hop ->
                mapOf(
                    "hop" to hop.hopNumber.toString(),
                    "ip" to (hop.ip ?: "*"),
                    "rtt" to hop.rttMs.firstOrNull()?.toString().orEmpty(),
                )
            },
        )
        val entry = TracerouteHistoryEntry(host = host, hopCount = hops.size, hopsJson = hopsJson)
        tracerouteHistoryDao.insert(entry)
    }

    fun buildExportText(): String {
        val current = _state.value
        val sb = StringBuilder()
        sb.appendLine("Traceroute to ${current.host}:")
        current.hops.forEach { hop ->
            if (hop.isTimeout) {
                sb.appendLine("${hop.hopNumber}  *")
            } else {
                val rtt = hop.rttMs.firstOrNull()?.let { "%.1f ms".format(it) } ?: ""
                val loc = hop.location?.let { l ->
                    val parts = listOfNotNull(
                        l.city.ifEmpty { null },
                        l.country.ifEmpty { null },
                    )
                    if (parts.isNotEmpty()) " [${parts.joinToString(", ")}]" else ""
                } ?: ""
                val anomaly = if (hop.anomalies.isNotEmpty()) {
                    " ⚠ " + hop.anomalies.joinToString(", ") { it.name }
                } else ""
                val unreachable = if (hop.isUnreachable) "destination unreachable" else ""
                sb.appendLine("${hop.hopNumber}  ${hop.ip ?: "*"}  $rtt$unreachable$loc$anomaly")
            }
        }
        return sb.toString().trimEnd()
    }

    private companion object {
        const val OPENED_TARGET = "opened_traceroute_target"
    }
}
