package com.ventouxlabs.netlens.feature.diagnosis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidenceReader
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface DiagnosisState {
    data object Ready : DiagnosisState
    data object Checking : DiagnosisState
    data class Finished(val evidence: DefaultNetworkEvidence) : DiagnosisState
}

@HiltViewModel
class DiagnosisViewModel @Inject constructor(
    private val reader: DefaultNetworkEvidenceReader,
    private val probe: DefaultNetworkProbe,
) : ViewModel() {
    private val state = MutableStateFlow<DiagnosisState>(DiagnosisState.Ready)
    val uiState = state.asStateFlow()
    private val endpointState = MutableStateFlow<DefaultNetworkProbeResult?>(null)
    val endpointResult = endpointState.asStateFlow()
    private val probing = MutableStateFlow(false)
    val isProbing = probing.asStateFlow()

    fun check() {
        if (state.value == DiagnosisState.Checking) return
        state.value = DiagnosisState.Checking
        viewModelScope.launch {
            val evidence = withContext(Dispatchers.IO) { reader.read() }
            state.value = DiagnosisState.Finished(evidence)
        }
    }

    fun checkEndpoint() {
        if (!probing.compareAndSet(false, true)) return
        endpointState.value = null
        viewModelScope.launch {
            try {
                endpointState.value = withContext(Dispatchers.IO) { probe.run() }
            } finally {
                probing.value = false
            }
        }
    }
}
