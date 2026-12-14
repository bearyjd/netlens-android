package com.ventouxlabs.netlens.feature.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.core.data.dao.EndpointDao
import com.ventouxlabs.netlens.core.data.model.EndpointCheck
import com.ventouxlabs.netlens.core.data.model.MonitoredEndpoint
import com.ventouxlabs.netlens.core.network.SsrfGuard
import com.ventouxlabs.netlens.feature.monitor.engine.EndpointChecker
import com.ventouxlabs.netlens.feature.monitor.model.MonitorUiState
import java.net.URL
import javax.inject.Inject
import com.ventouxlabs.netlens.core.network.DisplayText

@HiltViewModel
class MonitorViewModel @Inject constructor(
    private val endpointChecker: EndpointChecker,
    private val endpointDao: EndpointDao,
) : ViewModel() {

    private val _state = MutableStateFlow(MonitorUiState())
    val state: StateFlow<MonitorUiState> = _state.asStateFlow()

    private var checksJob: Job? = null

    init {
        viewModelScope.launch {
            endpointDao.getAllEndpoints().collect { endpoints ->
                _state.update { it.copy(endpoints = endpoints) }
            }
        }
        viewModelScope.launch {
            endpointDao.getLatestChecks().collect { latestChecks ->
                _state.update { it.copy(latestChecksByEndpointId = latestChecks.flattened().associateBy { check -> check.endpointId }) }
            }
        }
    }

    fun addEndpoint(
        label: String,
        url: String,
        intervalSeconds: Int = 60,
        latencyThresholdMs: Int = MonitoredEndpoint.DEFAULT_LATENCY_THRESHOLD_MS,
    ) {
        val trimmedUrl = url.trim()
        val host: String
        try {
            val parsed = URL(trimmedUrl)
            val scheme = parsed.protocol.lowercase()
            if (scheme != "http" && scheme != "https") {
                _state.update { it.copy(error = "URL must use http or https scheme") }
                return
            }
            host = parsed.host
        } catch (_: Exception) {
            _state.update { it.copy(error = "Invalid URL format") }
            return
        }
        viewModelScope.launch {
            if (isPrivateOrLoopback(host)) {
                _state.update { it.copy(error = "Private or loopback addresses are not allowed") }
                return@launch
            }
            val endpoint = MonitoredEndpoint(
                label = label.trim(),
                url = trimmedUrl,
                intervalSeconds = intervalSeconds,
                latencyThresholdMs = latencyThresholdMs,
            )
            endpointDao.insertEndpoint(endpoint)
        }
    }

    private suspend fun isPrivateOrLoopback(host: String): Boolean =
        withContext(Dispatchers.IO) { SsrfGuard.isPrivateOrLoopback(host) }

    fun removeEndpoint(endpoint: MonitoredEndpoint) {
        viewModelScope.launch {
            if (_state.value.selectedEndpoint?.id == endpoint.id) {
                checksJob?.cancel()
                _state.update { it.copy(selectedEndpoint = null, checks = emptyList()) }
            }
            endpointDao.deleteEndpoint(endpoint)
        }
    }

    fun selectEndpoint(endpoint: MonitoredEndpoint) {
        checksJob?.cancel()
        _state.update { it.copy(selectedEndpoint = endpoint, checks = emptyList()) }
        checksJob = viewModelScope.launch {
            endpointDao.getChecksForEndpoint(endpoint.id).collect { checks ->
                _state.update { it.copy(checks = checks.flattened()) }
            }
        }
    }

    // Checks saved by older versions hold the error text as it was received.
    private fun List<EndpointCheck>.flattened() =
        map { it.copy(errorMessage = DisplayText.flatten(it.errorMessage)) }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    fun deselectEndpoint() {
        checksJob?.cancel()
        _state.update { it.copy(selectedEndpoint = null, checks = emptyList()) }
    }

    fun checkNow(endpoint: MonitoredEndpoint) {
        viewModelScope.launch {
            _state.update { it.copy(isChecking = true, error = null) }
            try {
                val result = endpointChecker.check(endpoint.url)
                val check = result.copy(endpointId = endpoint.id)
                endpointDao.insertCheck(check)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Check failed") }
            } finally {
                _state.update { it.copy(isChecking = false) }
            }
        }
    }
}
