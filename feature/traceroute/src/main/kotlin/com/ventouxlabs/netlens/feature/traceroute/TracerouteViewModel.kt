package com.ventouxlabs.netlens.feature.traceroute

import com.ventouxlabs.netlens.core.network.IpVersion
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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.core.data.dao.TracerouteHistoryDao
import com.ventouxlabs.netlens.core.data.model.TracerouteHistoryEntry
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.LocalTargetAccess
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.fakesPingReplies
import com.ventouxlabs.netlens.feature.traceroute.engine.AnomalyDetector
import com.ventouxlabs.netlens.feature.traceroute.engine.HopGeolocator
import com.ventouxlabs.netlens.feature.traceroute.engine.PingFailedException
import com.ventouxlabs.netlens.feature.traceroute.engine.Tracer
import com.ventouxlabs.netlens.feature.traceroute.engine.addresses
import com.ventouxlabs.netlens.feature.traceroute.engine.addressesToPing
import com.ventouxlabs.netlens.feature.traceroute.engine.isValidTracerouteHost
import com.ventouxlabs.netlens.core.network.parseIpLiteral
import com.ventouxlabs.netlens.feature.traceroute.engine.routeProbes
import com.ventouxlabs.netlens.feature.traceroute.engine.withAnswers
import com.ventouxlabs.netlens.feature.traceroute.engine.withSamples
import com.ventouxlabs.netlens.feature.traceroute.model.HopLocation
import com.ventouxlabs.netlens.feature.traceroute.model.HopStats
import com.ventouxlabs.netlens.feature.traceroute.model.MAX_ROUNDS
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteUiState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.Inet6Address
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class TracerouteViewModel @Inject constructor(
    private val tracer: Tracer,
    private val tracerouteHistoryDao: TracerouteHistoryDao,
    private val hopGeolocator: HopGeolocator,
    private val interceptionDetector: ProbeInterceptionDetector,
    private val savedState: SavedStateHandle,
    private val localTargets: LocalTargetAccess,
) : ViewModel() {

    // Initial host handed to the screen, then the host field, once a saved target was opened.
    private val restored = savedState.get<ArrayList<String>>(OPENED_TARGET)
    private var initialHost = restored?.get(0)
    private val _state = MutableStateFlow(
        TracerouteUiState(
            host = restored?.get(1).orEmpty(),
            ipVersion = savedState.get<String>(IP_VERSION)?.let(IpVersion::valueOf) ?: IpVersion.AUTOMATIC,
        ),
    )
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
        // A measuring round may still be running; it must not write into the fresh state.
        traceJob?.cancel()
        currentRun++
        // A target carries no IP version, so the choice goes back to Automatic with the rest.
        savedState[IP_VERSION] = IpVersion.AUTOMATIC.name
        _state.value = TracerouteUiState(host = host)
        rememberOpenedTarget()
        return true
    }

    fun onHostChange(host: String) {
        _state.update { it.copy(host = host) }
        if (savedState.contains(OPENED_TARGET)) rememberOpenedTarget()
    }

    fun onIpVersionChange(version: IpVersion) {
        if (_state.value.isBusy || _state.value.isMeasuring) return
        savedState[IP_VERSION] = version.name
        _state.update { it.copy(ipVersion = version) }
    }

    private fun rememberOpenedTarget() {
        savedState[OPENED_TARGET] = arrayListOf(initialHost.orEmpty(), _state.value.host)
    }

    fun runTarget(host: String): Boolean {
        if (_state.value.isMeasuring || !HostName.canRun(host) ||
            !com.ventouxlabs.netlens.feature.traceroute.engine.isValidTracerouteHost(host) || !openTarget(host)
        ) return false
        startTrace(host)
        return true
    }

    fun startTrace(typedHost: String) {
        val host = HostName.removeTypingSpaces(typedHost)
        if (host != typedHost) onHostChange(host)
        traceJob?.cancel()
        val version = _state.value.ipVersion
        _state.update {
            it.copy(
                isTracing = true,
                isBusy = true,
                isGeoLoading = false,
                hops = emptyList(),
                error = null,
                noAddressFor = null,
                pingFailed = false,
                vpnAnswering = false,
                localNetworkBlocked = false,
                blockedHops = emptySet(),
                localAccessRestored = false,
                completedHost = null,
                rounds = 0,
                isMeasuring = false,
            )
        }

        val run = ++currentRun
        traceJob = viewModelScope.launch {
            var failed = false
            try {
                // A refused host is reported as such by the trace itself.
                if (isValidTracerouteHost(host) && tracer.lacksAddress(host, version)) {
                    if (run == currentRun) _state.update { it.copy(noAddressFor = version) }
                    return@launch
                }
                if (isValidTracerouteHost(host) && localTargets.isBlocked(host, version)) {
                    if (run == currentRun) _state.update { it.copy(localNetworkBlocked = true) }
                    return@launch
                }
                if (answeredByVpn(host)) {
                    showVpnAnswering()
                    return@launch
                }
                tracer.trace(host, version = version)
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

    /**
     * Re-reads access once the user is back from Settings. Only a new trace can bring the notice up.
     * Hops left out of the last round stay listed, because they still have no measurement.
     */
    fun refreshLocalNetworkAccess() {
        if (localTargets.isDenied()) return
        _state.update { it.copy(localNetworkBlocked = false, localAccessRestored = it.blockedHops.isNotEmpty()) }
    }

    fun stopTrace() {
        traceJob?.cancel()
        // The cancelled run's own cleanup is skipped once it is no longer current.
        currentRun++
        _state.update { it.copy(isTracing = false, isBusy = false, isMeasuring = false, isGeoLoading = false) }
    }

    /**
     * One more round of statistics. Each TTL of the finished trace is probed once more, which can
     * find another address there, and then each address known by now is pinged directly, once. The
     * numbers time an echo to that router, not the trace's own probe, and a router may ignore or
     * rate-limit pings. A VPN that comes up during the round discards it.
     */
    fun measureHops() {
        val current = _state.value
        val host = current.completedHost ?: return
        if (current.isBusy || current.isMeasuring || current.rounds >= MAX_ROUNDS) return
        val probes = routeProbes(current.hops)
        if (probes.isEmpty() && addressesToPing(current.hops).isEmpty()) return
        // The probes go to these addresses, which the name may no longer resolve to.
        val targets = probes.map { it.target }.distinct()

        _state.update { it.copy(isMeasuring = true) }
        val run = ++currentRun
        traceJob = viewModelScope.launch {
            try {
                if (answeredByVpn(host, targets)) {
                    if (run == currentRun) discardForVpn()
                    return@launch
                }
                val answers = eachLimited(probes) { tracer.probe(it.target, it.ttl) }
                val found = withAnswers(current.hops, answers)
                // Android still shows the private hops of a public route, but blocks an echo to them.
                val pingable = addressesToPing(found)
                val blocked = if (localTargets.isDenied()) pingable.filter { localTargets.isBlocked(it) } else emptyList()
                val samples = eachLimited(pingable - blocked.toSet()) { tracer.roundTrip(it) }
                // A VPN that came up meanwhile answers these probes itself.
                if (answeredByVpn(host, targets)) {
                    if (run == currentRun) discardForVpn()
                    return@launch
                }
                if (run != currentRun) return@launch
                // Access can come back while the round runs, after it chose what to leave out.
                val restored = blocked.isNotEmpty() && !localTargets.isDenied()
                // Nothing of the round is shown before this point, so a discarded one leaves nothing.
                _state.update {
                    it.copy(
                        hops = withSamples(found, samples),
                        blockedHops = blocked.toSet(),
                        localAccessRestored = restored,
                        rounds = it.rounds + 1,
                        isMeasuring = false,
                        isBusy = true,
                    )
                }
                locateLaterAddresses(run, addresses(found) - addresses(current.hops).toSet())
            } finally {
                if (run == currentRun) {
                    _state.update { it.copy(isMeasuring = false, isBusy = false, isGeoLoading = false) }
                }
            }
        }
    }

    private suspend fun <T, R> eachLimited(items: List<T>, ask: suspend (T) -> R): Map<T, R> = coroutineScope {
        val limit = Semaphore(MEASURE_PARALLELISM)
        items.map { item -> async { limit.withPermit { item to ask(item) } } }.awaitAll().toMap()
    }

    /** Looks up only [added], which no earlier lookup of this trace has seen. */
    private suspend fun locateLaterAddresses(run: Int, added: List<String>) {
        if (added.isEmpty()) return
        _state.update { it.copy(isGeoLoading = true) }
        val locations = try {
            hopGeolocator.lookupAll(added)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        if (run != currentRun) return
        _state.update { state ->
            state.copy(
                hops = state.hops.map { hop ->
                    hop.copy(
                        laterAddresses = hop.laterAddresses.map { it.copy(location = it.location ?: locations[it.ip]) },
                    )
                },
            )
        }
    }

    /**
     * A VPN that answers probes itself makes the first hop look like the destination, so nothing
     * traced under one is shown, looked up or saved. True when that is the case for [host].
     */
    private suspend fun answeredByVpn(host: String): Boolean =
        interceptionDetector.isIntercepted(host) ||
            interceptionDetector.fakesPingReplies(host, tracer::replies)

    /**
     * The same for a round, which probes the address literals in [targets] too. A name with rotating
     * answers can have been traced to many addresses. The slow test connections depend only on the
     * address family, so one carried target of each family stands for the rest, and the made-up
     * reply test runs once.
     */
    private suspend fun answeredByVpn(host: String, targets: List<String>): Boolean {
        if (interceptionDetector.isIntercepted(host)) return true
        val carried = targets.filter { interceptionDetector.routesThroughVpn(it) }
        if (carried.distinctBy { parseIpLiteral(it) is Inet6Address }.any { interceptionDetector.isIntercepted(it) }) {
            return true
        }
        return interceptionDetector.fakesPingReplies(carried.firstOrNull() ?: host, tracer::replies)
    }

    private fun discardForVpn() {
        showVpnAnswering()
        _state.update { it.copy(completedHost = null, rounds = 0) }
    }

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
                val loc = locationText(hop.location)
                val anomaly = if (hop.anomalies.isNotEmpty()) {
                    " ⚠ " + hop.anomalies.joinToString(", ") { it.name }
                } else ""
                val unreachable = if (hop.isUnreachable) "destination unreachable" else ""
                sb.appendLine("${hop.hopNumber}  ${DisplayText.flatten(hop.ip) ?: "*"}  $rtt$unreachable$loc$anomaly")
                hop.stats?.let { sb.appendLine("    ${statsLine(it)}") }
                if (hop.ip in current.blockedHops) sb.appendLine("    $BLOCKED_HOP_LINE")
            }
            hop.laterAddresses.forEach { later ->
                val ip = DisplayText.flatten(later.ip)
                sb.appendLine("    answered at this hop in a measuring round: $ip${locationText(later.location)}")
                later.stats?.let { sb.appendLine("        ${statsLine(it)}") }
                if (later.ip in current.blockedHops) sb.appendLine("        $BLOCKED_HOP_LINE")
            }
        }
        return sb.toString().trimEnd()
    }

    private fun locationText(location: HopLocation?): String {
        // ipwho.is answers are hostile text: no line breaks or control characters.
        val parts = listOfNotNull(DisplayText.flatten(location?.city), DisplayText.flatten(location?.country))
        return if (parts.isNotEmpty()) " [${parts.joinToString(", ")}]" else ""
    }

    private fun statsLine(stats: HopStats): String {
        val times = if (stats.received == 0) {
            "no reply"
        } else {
            "min/avg/max %.1f/%.1f/%.1f ms".format(Locale.ROOT, stats.minMs, stats.avgMs, stats.maxMs)
        }
        return "echo to this address: sent ${stats.sent}, received ${stats.received}, " +
            "loss ${stats.lossPercent}%, $times"
    }

    private companion object {
        const val MEASURE_PARALLELISM = 4
        const val BLOCKED_HOP_LINE = "not measured in the last round: Android was blocking this app from the local network"
        const val IP_VERSION = "traceroute_ip_version"
        const val OPENED_TARGET = "opened_traceroute_target"
    }
}
