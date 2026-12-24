package com.ventouxlabs.netlens.feature.lanthroughput

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.LanThroughputHistoryDao
import com.ventouxlabs.netlens.core.data.model.LanThroughputHistoryEntry
import com.ventouxlabs.netlens.core.iperf.ThroughputDirection
import com.ventouxlabs.netlens.core.iperf.ThroughputOutcome
import com.ventouxlabs.netlens.core.iperf.ThroughputRequest
import com.ventouxlabs.netlens.core.iperf.ThroughputResult
import com.ventouxlabs.netlens.core.iperf.ThroughputRunner
import com.ventouxlabs.netlens.core.network.LocalNetworkAccess
import com.ventouxlabs.netlens.feature.lanthroughput.model.LanThroughputUiState
import com.ventouxlabs.netlens.feature.lanthroughput.model.RunState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LanThroughputViewModel @Inject constructor(
    private val runner: ThroughputRunner,
    private val historyDao: LanThroughputHistoryDao,
    private val localNetworkAccess: LocalNetworkAccess,
) : ViewModel() {

    private val _state = MutableStateFlow(
        LanThroughputUiState(supported = runner.isSupported, run = if (runner.isSupported) RunState.Idle else RunState.Unsupported),
    )
    val state: StateFlow<LanThroughputUiState> = _state.asStateFlow()

    private var job: Job? = null

    fun setHost(text: String) = editInputs { copy(host = text.take(MAX_HOST_CHARS), run = settled(run)) }

    fun setPort(text: String) = editInputs { copy(port = text.filter { it.isDigit() }.take(5), run = settled(run)) }

    fun setSeconds(seconds: Int) = editInputs {
        if (seconds in LanThroughputUiState.DURATIONS) copy(seconds = seconds, run = settled(run)) else this
    }

    fun setDirection(direction: ThroughputDirection) = editInputs { copy(direction = direction, run = settled(run)) }

    /** Starts one test. The target is validated by the engine's policy, never here. */
    fun start() {
        val current = _state.value
        if (!current.supported || !current.inputsEnabled) return
        if (localNetworkAccess.isDenied()) {
            showBlocked()
            return
        }
        val request = ThroughputRequest(
            host = current.host.trim(),
            port = current.port.toIntOrNull() ?: 0,
            seconds = current.seconds,
            direction = current.direction,
        )
        _state.update { it.copy(run = RunState.Running, localNetworkBlocked = false) }
        job = viewModelScope.launch {
            // A cancelled coroutine never reaches the update; cancel() owns the visible state then.
            val next = toRunState(runner.measure(request), request)
            // Asked again before saving: a run that lost access part way is not a measurement.
            if (localNetworkAccess.isDenied()) {
                showBlocked()
                return@launch
            }
            if (next is RunState.Done) saveRun(next, request)
            _state.update { it.copy(run = next) }
        }
    }

    /** The notice takes the place of any result. */
    private fun showBlocked() {
        _state.update { it.copy(run = RunState.Idle, localNetworkBlocked = true) }
    }

    /** Re-reads access once the user is back from Settings. Only a start can bring the notice up. */
    fun refreshLocalNetworkAccess() {
        if (localNetworkAccess.isDenied()) return
        _state.update { it.copy(localNetworkBlocked = false) }
    }

    /**
     * Only a completed run is stored; cancelled, failed and refused runs never become zero-speed
     * rows. A failed write must not hide the number the user just measured.
     */
    private suspend fun saveRun(done: RunState.Done, request: ThroughputRequest) {
        try {
            historyDao.insert(
                LanThroughputHistoryEntry(
                    host = done.host,
                    port = request.port,
                    direction = if (done.direction == ThroughputDirection.DOWNLOAD) {
                        LanThroughputHistoryEntry.DIRECTION_DOWNLOAD
                    } else {
                        LanThroughputHistoryEntry.DIRECTION_UPLOAD
                    },
                    requestedSeconds = request.seconds,
                    measuredSeconds = done.seconds,
                    bytes = done.bytes,
                    megabitsPerSecond = done.megabitsPerSecond,
                ),
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // History is best effort here.
        }
    }

    /** Stops the traffic. The state shows Stopping until the native session has been released. */
    fun cancel() {
        val running = job ?: return
        if (_state.value.run !is RunState.Running) return
        _state.update { it.copy(run = RunState.Stopping) }
        job = null
        viewModelScope.launch {
            running.cancel()
            running.join()
            _state.update { it.copy(run = RunState.Cancelled) }
        }
    }

    /** A foreground-only test must not keep sending while the app is not visible. */
    fun stopForBackground() = cancel()

    private fun editInputs(change: LanThroughputUiState.() -> LanThroughputUiState) {
        _state.update { if (it.inputsEnabled) it.change() else it }
    }

    /** An edited form clears a finished result so a stale number is not shown next to new inputs. */
    private fun settled(run: RunState): RunState = if (run is RunState.Idle || run is RunState.Unsupported) run else RunState.Idle

    private fun toRunState(result: ThroughputResult, request: ThroughputRequest): RunState = when (result) {
        is ThroughputResult.Refused -> RunState.Refused(result.reason)
        ThroughputResult.Busy -> RunState.Busy
        ThroughputResult.Unsupported -> RunState.Unsupported
        is ThroughputResult.Finished -> when (val outcome = result.outcome) {
            is ThroughputOutcome.Completed -> RunState.Done(
                direction = request.direction,
                host = request.host,
                megabitsPerSecond = outcome.bitsPerSecond / 1_000_000.0,
                bytes = outcome.bytes,
                seconds = outcome.seconds,
            )
            ThroughputOutcome.Cancelled -> RunState.Cancelled
            is ThroughputOutcome.Failed -> RunState.Failed(outcome.errno)
        }
    }

    private companion object {
        const val MAX_HOST_CHARS = 64
    }
}
