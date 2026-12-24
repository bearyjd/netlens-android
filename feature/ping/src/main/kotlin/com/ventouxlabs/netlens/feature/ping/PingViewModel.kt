package com.ventouxlabs.netlens.feature.ping

import com.ventouxlabs.netlens.core.network.parseIpLiteral
import com.ventouxlabs.netlens.core.network.IpVersion
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.core.data.dao.PingHistoryDao
import com.ventouxlabs.netlens.core.data.model.PingHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.PingTargetOptions
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.LocalTargetAccess
import com.ventouxlabs.netlens.core.network.ProbeInterceptionDetector
import com.ventouxlabs.netlens.core.network.fakesPingReplies
import com.ventouxlabs.netlens.core.ui.R as CoreUiR
import com.ventouxlabs.netlens.core.ui.UiText
import com.ventouxlabs.netlens.feature.ping.engine.Pinger
import com.ventouxlabs.netlens.feature.ping.engine.PingTimeoutFiller
import com.ventouxlabs.netlens.feature.ping.engine.isValidPingHost
import com.ventouxlabs.netlens.feature.ping.engine.pausableContinuous
import com.ventouxlabs.netlens.feature.ping.engine.replies
import com.ventouxlabs.netlens.feature.ping.model.PingMode
import com.ventouxlabs.netlens.feature.ping.model.PingPause
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import com.ventouxlabs.netlens.feature.ping.model.PingSummary
import com.ventouxlabs.netlens.feature.ping.model.PingTimelineEntry
import com.ventouxlabs.netlens.feature.ping.model.PingUiState
import com.ventouxlabs.netlens.feature.ping.model.Recovery
import com.ventouxlabs.netlens.feature.ping.model.TimeoutEvidence
import com.ventouxlabs.netlens.feature.ping.model.pingTimeline
import com.ventouxlabs.netlens.feature.ping.service.PingServiceController
import javax.inject.Inject

@HiltViewModel
class PingViewModel @Inject constructor(
    private val pinger: Pinger,
    private val pingHistoryDao: PingHistoryDao,
    private val serviceController: PingServiceController,
    private val savedStateHandle: SavedStateHandle,
    private val interceptionDetector: ProbeInterceptionDetector,
    private val localTargets: LocalTargetAccess,
) : ViewModel() {

    // Restore an opened target together with the navigation argument it replaced.
    private val openedTargetForm = savedStateHandle.get<ArrayList<String>>(OPENED_TARGET_FORM)
    private var lastInitialHost = openedTargetForm?.get(2)
    private val _state = MutableStateFlow(
        PingUiState(
            host = openedTargetForm?.get(0).orEmpty(),
            mode = openedTargetForm?.get(1)?.let(PingMode::valueOf) ?: PingMode.FIXED,
            selectedCount = savedStateHandle[SELECTED_COUNT] ?: 4,
            ipVersion = savedStateHandle.get<String>(IP_VERSION)?.let(IpVersion::valueOf) ?: IpVersion.AUTOMATIC,
        ),
    )
    val state: StateFlow<PingUiState> = _state.asStateFlow()

    private var pingJob: Job? = null

    /** Decides whether the target is out of reach, before the run and its service begin. */
    private var accessJob: Job? = null
    private var elapsedJob: Job? = null
    private var watchdogJob: Job? = null
    private var recheckJob: Job? = null
    private var startTime: Long = 0
    private var serviceActive = false
    private var pingSessionId = 0
    private var fixedCount = 0

    /** Pauses and resumes of the current run. Odd while paused. */
    private var pauseToggles = MutableStateFlow(0)
    private var pausedAt = 0L

    /** Paused time already closed in the current run; it does not count toward the run's length. */
    private var pausedTotalMs = 0L

    /** Monotonic, so a wall-clock change cannot shorten or stretch a pause. Replaced by tests. */
    internal var currentTimeMs: () -> Long = { System.nanoTime() / 1_000_000 }

    private var cumulativeMinMs = Float.MAX_VALUE
    private var cumulativeMaxMs = 0f
    private var cumulativeLatencySum = 0.0
    private var cumulativeLatencyCount = 0

    init {
        viewModelScope.launch {
            serviceController.stopRequested.collect { requested ->
                if (requested && _state.value.isPinging && _state.value.mode == PingMode.CONTINUOUS) {
                    stopPing()
                }
            }
        }
    }

    fun applyInitialHost(host: String) {
        if (host == lastInitialHost) return
        lastInitialHost = host
        onHostChange(host)
    }

    fun onHostChange(host: String) {
        _state.update { it.copy(host = host) }
        if (savedStateHandle.contains(OPENED_TARGET_FORM)) saveOpenedTargetForm()
    }

    fun onModeChanged(mode: PingMode) {
        if (_state.value.isPinging) return
        _state.update { it.copy(mode = mode) }
        if (savedStateHandle.contains(OPENED_TARGET_FORM)) saveOpenedTargetForm()
    }

    fun onCountChanged(count: Int) {
        savedStateHandle[SELECTED_COUNT] = count
        _state.update { it.copy(selectedCount = count) }
    }

    fun onIpVersionChanged(version: IpVersion) {
        if (_state.value.isPinging) return
        savedStateHandle[IP_VERSION] = version.name
        _state.update { it.copy(ipVersion = version) }
    }

    fun runFixed(host: String, count: Int): Boolean {
        if (count !in listOf(4, 8, 16) || !HostName.canRun(host) || !isValidPingHost(host)) return false
        if (!loadTarget(PingTargetOptions(host, count))) return false
        startPing(host, count)
        return true
    }

    fun loadTarget(target: PingTargetOptions): Boolean {
        val current = _state.value
        if (current.isPinging) return false
        val count = target.packetCount ?: current.selectedCount
        savedStateHandle[SELECTED_COUNT] = count
        // A target carries no IP version, so the choice goes back to Automatic with the rest.
        savedStateHandle[IP_VERSION] = IpVersion.AUTOMATIC.name
        // The cleared run's checks carry on, because its history row waits for them, but they
        // must not warn on the opened target.
        pingSessionId++
        _state.value = PingUiState(
            host = target.host,
            mode = if (target.packetCount == null) PingMode.CONTINUOUS else PingMode.FIXED,
            selectedCount = count,
        )
        saveOpenedTargetForm()
        return true
    }

    private fun saveOpenedTargetForm() {
        val current = _state.value
        savedStateHandle[OPENED_TARGET_FORM] = arrayListOf(current.host, current.mode.name, lastInitialHost.orEmpty())
    }

    fun startPing(typedHost: String, count: Int) {
        val host = HostName.removeTypingSpaces(typedHost)
        // The field shows what is pinged, which is also what History and a saved target record.
        if (host != typedHost) onHostChange(host)
        accessJob?.cancel()
        pingJob?.cancel()
        elapsedJob?.cancel()
        watchdogJob?.cancel()
        recheckJob?.cancel()
        if (serviceActive) {
            serviceActive = false
            serviceController.stop()
        }
        val currentSessionId = ++pingSessionId
        cumulativeMinMs = Float.MAX_VALUE
        cumulativeMaxMs = 0f
        cumulativeLatencySum = 0.0
        cumulativeLatencyCount = 0
        val isContinuous = _state.value.mode == PingMode.CONTINUOUS
        val version = _state.value.ipVersion
        val runTarget = PingTargetOptions(host, count.takeUnless { isContinuous })
        _state.update {
            it.copy(
                isPinging = true,
                isPaused = false,
                pauses = emptyList(),
                resultTarget = runTarget,
                // An address has one version, whatever the choice says.
                resultIpVersion = if (parseIpLiteral(host) == null) version else IpVersion.AUTOMATIC,
                results = emptyList(),
                summary = null,
                error = null,
                endedPausedTooLong = false,
                vpnAnswering = false,
                vpnAnsweredDuringRun = false,
                localNetworkBlocked = false,
                totalSent = 0,
                totalReceived = 0,
                elapsedMs = 0,
            )
        }

        // Before the foreground service starts: stopping it again at once, before it has posted its
        // notification, makes Android end the app.
        if (!isValidPingHost(host)) {
            _state.update { it.copy(isPinging = false, error = UiText.Resource(R.string.ping_error_invalid_host)) }
            return
        }

        val mayLackAddress = version != IpVersion.AUTOMATIC && parseIpLiteral(host) == null
        if (!localTargets.isDenied() && !mayLackAddress) {
            beginRun(currentSessionId, host, count, isContinuous, version)
            return
        }
        // Also before the service starts, for the same reason. The name is looked up off this thread.
        accessJob = viewModelScope.launch {
            val missing = mayLackAddress && pinger.lacksAddress(host, version)
            val blocked = !missing && localTargets.isBlocked(host, version)
            if (currentSessionId != pingSessionId) return@launch
            if (missing) {
                val message = if (version == IpVersion.IPV6) CoreUiR.string.ip_version_no_ipv6 else CoreUiR.string.ip_version_no_ipv4
                _state.update { it.copy(isPinging = false, error = UiText.Resource(message)) }
            } else if (blocked) {
                _state.update { it.copy(isPinging = false, localNetworkBlocked = true) }
            } else {
                beginRun(currentSessionId, host, count, isContinuous, version)
            }
        }
    }

    /** Re-reads access once the user is back from Settings. Only a new run can bring the notice up. */
    fun refreshLocalNetworkAccess() {
        if (!localTargets.isDenied()) _state.update { it.copy(localNetworkBlocked = false) }
    }

    private fun beginRun(
        currentSessionId: Int,
        host: String,
        count: Int,
        isContinuous: Boolean,
        version: IpVersion,
    ) {
        startTime = currentTimeMs()
        pausedTotalMs = 0
        val toggles = MutableStateFlow(0)
        pauseToggles = toggles
        // The screen passes its count selector regardless of mode; a continuous run has no
        // packet budget, and a stale fixed count must not cap its watchdog.
        fixedCount = if (isContinuous) 0 else count

        if (isContinuous) {
            try {
                serviceController.start(host)
            } catch (_: IllegalStateException) {
                // Android refuses the service when the app went to the background during the lookup.
                _state.update { it.copy(isPinging = false, error = UiText.Resource(R.string.ping_error_failed)) }
                return
            }
            serviceActive = true
            startElapsedTimer()
        }

        val flow = if (isContinuous) {
            pinger.pausableContinuous(host, version, toggles)
        } else {
            pinger.ping(host, count, version)
        }

        restartWatchdog(currentSessionId, isContinuous, host)

        // Alongside the run, not before it: replies from a real host are still real, so the run
        // is not held back. Only saving it waits for the verdict.
        val checks = RunChecks(currentSessionId, host)
        startCheck(checks)
        if (isContinuous) startRechecks(checks, toggles)

        pingJob = viewModelScope.launch {
            // `.catch` swallows the failure, so the downstream `.onCompletion` sees a null
            // cause on the error path too — this flag is what actually distinguishes "ran to
            // the end" from "blew up", and the completion fill must only run for the former.
            var failed = false
            flow
                .catch { e ->
                    failed = true
                    watchdogJob?.cancel()
                    _state.update {
                        it.copy(
                            isPinging = false,
                            isPaused = false,
                            error = UiText.of(e.message, R.string.ping_error_failed),
                        )
                    }
                }
                .onCompletion { cause ->
                    // Session guard around the WHOLE body, not just the service stop: job
                    // cancellation resumes this collector asynchronously, so a stale session's
                    // completion can run after a new startPing has installed its own watchdog
                    // and elapsed jobs — and would otherwise cancel them. The Start button's
                    // isPinging gate happens to prevent that today, but that invariant lives in
                    // the UI layer, which this block cannot rely on.
                    if (currentSessionId != pingSessionId) return@onCompletion
                    watchdogJob?.cancel()
                    elapsedJob?.cancel()
                    recheckJob?.cancel()
                    endPause()
                    // A fixed run that ended on its own with fewer rows than packets got no
                    // reply for the remainder — Android's ping prints nothing for those, so
                    // the loss is derived here. Not on cancellation: the user stopping the
                    // run means the missing packets were never sent, not lost.
                    if (cause == null && !failed && !isContinuous) {
                        applyReconciling(isContinuous = false, host = host, segment = 0) {
                            PingTimeoutFiller.completionFill(it, fixedCount)
                        }
                    }
                    _state.update { current ->
                        current.copy(
                            isPinging = false,
                            summary = current.summary ?: computeSummary(current),
                        )
                    }
                    if (serviceActive) {
                        serviceActive = false
                        serviceController.stop()
                    }
                    // Read now: a new run or an opened target may replace the state during the wait.
                    val entry = historyEntry(host, isContinuous) ?: return@onCompletion
                    withContext(NonCancellable) {
                        saveUnlessIntercepted(entry, checks)
                    }
                }
                .collect { result ->
                    val reconciled = applyReconciling(isContinuous, host, result.segment) {
                        PingTimeoutFiller.reconcile(it, result)
                    }
                    // AFTER reconciliation, gated on a reply actually being counted: ping emits
                    // `(DUP!)` lines that the unanchored reply regex parses into a same-seq
                    // result, which reconcile then drops — its latency must not pollute the
                    // min/avg/max that feed the notification and ping history. receivedDelta > 0
                    // is exactly "this reply was newly counted" (append or late upgrade).
                    // Mutating these inside the transform lambda would double-count on a CAS
                    // retry, so they update here and the summary is refreshed below — that
                    // refresh is a pure recomputation, safe to retry.
                    if (result.latencyMs != null && reconciled.receivedDelta > 0) {
                        cumulativeLatencySum += result.latencyMs
                        cumulativeLatencyCount++
                        if (result.latencyMs < cumulativeMinMs) cumulativeMinMs = result.latencyMs
                        if (result.latencyMs > cumulativeMaxMs) cumulativeMaxMs = result.latencyMs
                        if (isContinuous) {
                            _state.update {
                                it.copy(summary = computeLiveSummary(it.results, it.totalSent, it.totalReceived))
                            }
                        }
                    }
                    // A reply already on its way when the run was paused must not restart it.
                    if (!_state.value.isPaused) restartWatchdog(currentSessionId, isContinuous, host)
                }
        }
    }

    /** Stops sending without ending the run. Continuous runs only. */
    fun pausePing() {
        val current = _state.value
        if (!current.isPinging || current.isPaused || current.mode != PingMode.CONTINUOUS) return
        // The run has not begun yet, so there is nothing to pause.
        if (accessJob?.isActive == true) return
        watchdogJob?.cancel()
        pausedAt = currentTimeMs()
        _state.update {
            it.copy(isPaused = true, pauses = it.pauses + PingPause(segment = pauseToggles.value / 2))
        }
        pauseToggles.value++
        refreshNotification(checkNotNull(current.resultTarget).host)
    }

    fun resumePing() {
        val current = _state.value
        if (!current.isPinging || !current.isPaused) return
        val host = checkNotNull(current.resultTarget).host
        endPause()
        pauseToggles.value++
        restartWatchdog(pingSessionId, isContinuous = true, host = host)
        refreshNotification(host)
    }

    private fun endPause() {
        if (!_state.value.isPaused) return
        val duration = (currentTimeMs() - pausedAt).coerceAtLeast(0)
        pausedTotalMs += duration
        _state.update {
            it.copy(
                isPaused = false,
                pauses = it.pauses.map { pause -> if (pause.durationMs == null) pause.copy(durationMs = duration) else pause },
            )
        }
    }

    /**
     * Reconciles against the current result list and applies the outcome, atomically.
     *
     * [transform] runs *inside* the `update` lambda, against the list the compare-and-set is
     * actually about to replace — deriving the reconciled list outside and writing it in would
     * silently re-apply a stale read if `update` ever retried, and it would only be safe because
     * everything runs on `Main.immediate` with no suspension, an invariant this function has no
     * control over.
     *
     * Counters move by the reconciler's deltas, not by +1 per event: one reply can account for
     * several packets at once (gap-filled timeouts), and a late reply upgrades a timeout row
     * without any new packet having been sent.
     */
    private fun applyReconciling(
        isContinuous: Boolean,
        host: String,
        segment: Int,
        transform: (List<PingResult>) -> PingTimeoutFiller.Reconciled,
    ): PingTimeoutFiller.Reconciled {
        var applied: PingTimeoutFiller.Reconciled? = null
        _state.update { current ->
            // ping numbers from the start again after a pause, so only this stretch is compared.
            val (own, others) = current.results.partition { it.segment == segment }
            val reconciled = transform(own)
            applied = reconciled
            val (earlier, later) = others.partition { it.segment < segment }
            val allResults = earlier + reconciled.results.map { it.copy(segment = segment) } + later
            val newResults = if (isContinuous) allResults.takeLast(ROLLING_BUFFER_SIZE) else allResults
            // A pause older than a dropped row has left the window too.
            val dropped = allResults.getOrNull(allResults.size - newResults.size - 1)
            val newSent = current.totalSent + reconciled.sentDelta
            val newReceived = current.totalReceived + reconciled.receivedDelta
            current.copy(
                results = newResults,
                pauses = if (dropped == null) current.pauses else current.pauses.filter { it.segment >= dropped.segment },
                totalSent = newSent,
                totalReceived = newReceived,
                summary = if (isContinuous) {
                    computeLiveSummary(newResults, newSent, newReceived)
                } else {
                    current.summary
                },
            )
        }
        if (isContinuous) refreshNotification(host)
        return checkNotNull(applied) { "update ran at least once" }
    }

    private fun refreshNotification(host: String) {
        val s = _state.value
        serviceController.updateNotification(
            host = host,
            sent = s.totalSent,
            lossPercent = s.summary?.lossPercent ?: 0f,
            vpnAnswered = s.vpnAnsweredDuringRun,
            paused = s.isPaused,
        )
    }

    /**
     * Starts a check that finishes even if this ViewModel is cleared meanwhile, since a history
     * row may be waiting for it. Undispatched, so it is shielded before anything can cancel it.
     */
    private fun startCheck(run: RunChecks) {
        run.pending = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) { checkInterception(run) }
        }
    }

    /** A VPN can be turned on or off during a continuous run. One check at a time. */
    private fun startRechecks(run: RunChecks, toggles: StateFlow<Int>) {
        recheckJob = viewModelScope.launch {
            while (isActive) {
                run.pending?.join()
                delay(VPN_RECHECK_INTERVAL_MS)
                // A check sends probes, and a paused run sends nothing.
                toggles.first { it % 2 == 0 }
                startCheck(run)
            }
        }
    }

    private suspend fun checkInterception(run: RunChecks) {
        val intercepted = interceptionDetector.isIntercepted(run.host) ||
            interceptionDetector.fakesPingReplies(run.host, pinger::replies)
        if (intercepted) run.flagged = true
        // The verdict still counts for its own run, but the screen has moved on.
        if (run.sessionId != pingSessionId) return
        _state.update { it.copy(vpnAnswering = intercepted, vpnAnsweredDuringRun = run.flagged) }
        // At once, not with the next packet. Never after the service stopped: that would post a
        // notification nothing removes.
        if (intercepted && serviceActive) refreshNotification(run.host)
    }

    /**
     * Paints a timeout row when the stream goes silent — the case no reply can ever reveal.
     *
     * Android's ping prints nothing for a lost packet, so a completely dead host produces no
     * output at all: without this, a continuous ping against it shows an empty list forever and
     * a fixed run shows nothing until the process finally exits. First synthetic row after
     * [WATCHDOG_SILENCE_MS] of silence, then one per [WATCHDOG_INTERVAL_MS], matching the 1s
     * send interval. Every real result restarts the clock; a fixed run stops at [fixedCount]
     * rows (the completion fill owns the remainder).
     */
    private fun restartWatchdog(sessionId: Int, isContinuous: Boolean, host: String) {
        watchdogJob?.cancel()
        watchdogJob = viewModelScope.launch {
            delay(WATCHDOG_SILENCE_MS)
            while (isActive && sessionId == pingSessionId && _state.value.isPinging) {
                if (!isContinuous && _state.value.results.size >= fixedCount) break
                applyReconciling(isContinuous, host, segment = pauseToggles.value / 2) {
                    PingTimeoutFiller.reconcile(it, PingTimeoutFiller.nextWatchdogTimeout(it))
                }
                delay(WATCHDOG_INTERVAL_MS)
            }
        }
    }

    fun stopPing() {
        if (accessJob?.isActive == true) {
            accessJob?.cancel()
            // Nothing has begun, so no run will end and report it.
            _state.update { it.copy(isPinging = false) }
        }
        pingJob?.cancel()
        elapsedJob?.cancel()
        watchdogJob?.cancel()
        recheckJob?.cancel()
    }

    override fun onCleared() {
        super.onCleared()
        pingJob?.cancel()
        elapsedJob?.cancel()
        watchdogJob?.cancel()
        recheckJob?.cancel()
        if (serviceActive) {
            serviceActive = false
            serviceController.stop()
        }
    }

    /** Time the run has been sending: paused stretches, finished or still open, are left out. */
    private fun activeElapsedMs(): Long {
        val now = currentTimeMs()
        val openPause = if (_state.value.isPaused) now - pausedAt else 0L
        return (now - startTime - pausedTotalMs - openPause).coerceAtLeast(0)
    }

    private fun startElapsedTimer() {
        elapsedJob = viewModelScope.launch {
            while (isActive) {
                val elapsed = activeElapsedMs()
                _state.update { it.copy(elapsedMs = elapsed) }
                if (elapsed >= MAX_CONTINUOUS_DURATION_MS) {
                    pingJob?.cancel()
                    break
                }
                // Paused time is not in the cap above, so a run left paused needs a bound of its
                // own. Ending it the same way stops the service and saves the History entry.
                if (_state.value.isPaused && currentTimeMs() - pausedAt >= MAX_PAUSE_MS) {
                    _state.update { it.copy(endedPausedTooLong = true) }
                    pingJob?.cancel()
                    break
                }
                delay(1000)
            }
        }
    }

    /** The history row for the run that just ended, or null when it sent nothing. */
    private fun historyEntry(host: String, isContinuous: Boolean): PingHistoryEntry? {
        val state = _state.value
        val summary = state.summary ?: return null
        val sentCount = if (isContinuous) state.totalSent else summary.transmitted
        val receivedCount = if (isContinuous) state.totalReceived else summary.received
        if (sentCount == 0) return null
        return PingHistoryEntry(
            host = host,
            sentCount = sentCount,
            receivedCount = receivedCount,
            minMs = summary.minMs,
            avgMs = summary.avgMs,
            maxMs = summary.maxMs,
            mode = (if (isContinuous) PingMode.CONTINUOUS else PingMode.FIXED).name,
        )
    }

    /** History holds no run that a VPN may have answered at any point. */
    private suspend fun saveUnlessIntercepted(entry: PingHistoryEntry, run: RunChecks) {
        run.pending?.join()
        // A VPN turned on since the last check would otherwise go unnoticed. A fixed run has only
        // the one from its start.
        if (!run.flagged) checkInterception(run)
        if (!run.flagged) pingHistoryDao.insert(entry)
    }

    private fun computeLiveSummary(
        windowResults: List<PingResult>,
        totalSent: Int,
        totalReceived: Int,
    ): PingSummary {
        val lossPercent = if (totalSent > 0) {
            ((totalSent - totalReceived).toFloat() / totalSent) * 100f
        } else {
            0f
        }
        val avg = if (cumulativeLatencyCount > 0) {
            (cumulativeLatencySum / cumulativeLatencyCount).toFloat()
        } else {
            0f
        }

        val windowLatencies = windowResults.mapNotNull { it.latencyMs }
        val jitter = if (windowLatencies.size >= 2) {
            val windowAvg = windowLatencies.average().toFloat()
            val variance = windowLatencies.map { (it - windowAvg) * (it - windowAvg) }.average().toFloat()
            kotlin.math.sqrt(variance.toDouble()).toFloat()
        } else {
            0f
        }

        return PingSummary(
            transmitted = totalSent,
            received = totalReceived,
            lossPercent = lossPercent,
            minMs = if (cumulativeMinMs == Float.MAX_VALUE) 0f else cumulativeMinMs,
            avgMs = avg,
            maxMs = cumulativeMaxMs,
            jitterMs = jitter,
        )
    }

    private fun computeSummary(current: PingUiState): PingSummary? {
        val results = current.results
        if (results.isEmpty()) return null

        val latencies = results.mapNotNull { it.latencyMs }
        val transmitted = results.size
        val received = results.count { !it.isTimeout }
        val lossPercent = if (transmitted > 0) {
            ((transmitted - received).toFloat() / transmitted) * 100f
        } else {
            0f
        }
        val avg = if (latencies.isNotEmpty()) latencies.average().toFloat() else 0f
        val jitter = if (latencies.size >= 2) {
            val variance = latencies.map { (it - avg) * (it - avg) }.average().toFloat()
            kotlin.math.sqrt(variance.toDouble()).toFloat()
        } else {
            0f
        }

        return PingSummary(
            transmitted = transmitted,
            received = received,
            lossPercent = lossPercent,
            minMs = latencies.minOrNull() ?: 0f,
            avgMs = avg,
            maxMs = latencies.maxOrNull() ?: 0f,
            jitterMs = jitter,
        )
    }

    /** [vpnWarning] is included when a VPN answered probes during the run; [pausedTooLongNote] when a pause ended it. */
    fun buildExportText(vpnWarning: String, pausedTooLongNote: String = ""): String {
        val current = _state.value
        val sb = StringBuilder()
        sb.appendLine("Ping results for ${current.host}:")
        if (current.vpnAnsweredDuringRun) {
            sb.appendLine(vpnWarning)
        }
        if (current.mode == PingMode.CONTINUOUS) {
            sb.appendLine("Mode: Continuous")
        }
        when (current.resultIpVersion) {
            IpVersion.AUTOMATIC -> Unit
            IpVersion.IPV4 -> sb.appendLine("IP version: IPv4")
            IpVersion.IPV6 -> sb.appendLine("IP version: IPv6")
        }
        pingTimeline(current.results, current.pauses).forEach { sb.appendLine(exportLine(it)) }
        if (current.endedPausedTooLong) sb.appendLine(pausedTooLongNote)
        current.summary?.let { s ->
            sb.appendLine("--- Statistics ---")
            if (current.mode == PingMode.CONTINUOUS) {
                sb.appendLine(
                    "Sent: ${current.totalSent}, Received: ${current.totalReceived}, Loss: %.0f%%".format(s.lossPercent),
                )
            } else {
                sb.appendLine(
                    "Sent: ${s.transmitted}, Received: ${s.received}, Loss: %.0f%%".format(s.lossPercent),
                )
            }
            sb.appendLine(
                "Min: %.1fms, Avg: %.1fms, Max: %.1fms, Jitter: %.1fms".format(
                    s.minMs,
                    s.avgMs,
                    s.maxMs,
                    s.jitterMs,
                ),
            )
        }
        return sb.toString().trimEnd()
    }

    private fun exportLine(entry: PingTimelineEntry): String = when (entry) {
        is PingTimelineEntry.Unsampled -> {
            val length = entry.pause.durationMs?.let { " for ${if (it < 1000) "<1s" else "${it / 1000}s"}" }.orEmpty()
            "Paused$length, no pings sent"
        }
        is PingTimelineEntry.Sample -> {
            val r = entry.result
            if (r.isTimeout) {
                val kind = when (r.evidence) {
                    TimeoutEvidence.REPORTED -> "timeout"
                    TimeoutEvidence.SEQUENCE_GAP -> "inferred timeout"
                    TimeoutEvidence.SILENCE -> "no reply seen, send not confirmed"
                }
                "seq=${r.sequenceNumber} $kind"
            } else {
                val ttlPart = r.ttl?.let { " ttl=$it" } ?: ""
                val msPart = r.latencyMs?.let { " time=%.1fms".format(it) } ?: ""
                val marker = when (entry.recovery) {
                    Recovery.AFTER_NO_REPLY -> " (first reply after a gap in replies)"
                    Recovery.AFTER_PAUSE -> " (first reply after the pause)"
                    null -> ""
                }
                "seq=${r.sequenceNumber}$msPart$ttlPart$marker"
            }
        }
    }

    /** One run's VPN checks, kept per run because the screen state can move on before they end. */
    private class RunChecks(val sessionId: Int, val host: String) {
        /** Set by any check of the run and never cleared. */
        var flagged = false

        /** The check started most recently. An earlier one has always finished by then. */
        var pending: Job? = null
    }

    companion object {
        private const val OPENED_TARGET_FORM = "opened_ping_target_form"
        private const val IP_VERSION = "ping_ip_version"
        private const val SELECTED_COUNT = "ping_selected_count"
        private const val ROLLING_BUFFER_SIZE = 100
        private const val MAX_CONTINUOUS_DURATION_MS = 3_600_000L

        /** One pause may last this long before the run ends. */
        internal const val MAX_PAUSE_MS = 3_600_000L
        private const val VPN_RECHECK_INTERVAL_MS = 30_000L

        /** Silence before the first synthetic timeout: 1s send interval + generous reply grace. */
        private const val WATCHDOG_SILENCE_MS = 3_000L

        /**
         * Cadence of further synthetic timeouts while silent. MUST match the real send interval
         * — `PingerImpl` pings with `-i 1` (continuous) and the 1s default (fixed). If that
         * interval ever changes, this drifts silently and paints phantom timeouts; there is no
         * test that can link the two, so `PingerImpl` carries the mirror comment.
         */
        private const val WATCHDOG_INTERVAL_MS = 1_000L
    }
}
