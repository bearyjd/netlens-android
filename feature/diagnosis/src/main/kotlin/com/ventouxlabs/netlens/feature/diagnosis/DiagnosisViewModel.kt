package com.ventouxlabs.netlens.feature.diagnosis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidenceReader
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbe
import com.ventouxlabs.netlens.core.network.DefaultNetworkProbeResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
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
class DiagnosisViewModel internal constructor(
    private val readEvidence: () -> DefaultNetworkEvidence,
    private val runProbe: suspend () -> DefaultNetworkProbeResult,
    private val io: CoroutineDispatcher,
    internal val readSaved: suspend () -> SavedResults = { SavedResults() },
) : ViewModel() {
    // The network classes are final and read real connectivity state, so tests build the ViewModel
    // through the constructor above with plain functions instead.
    @Inject
    internal constructor(reader: DefaultNetworkEvidenceReader, probe: DefaultNetworkProbe, history: DiagnosisHistory) :
        this(reader::read, probe::run, Dispatchers.IO, history::read)

    private val state = MutableStateFlow<DiagnosisState>(DiagnosisState.Ready)
    val uiState = state.asStateFlow()
    private val endpointState = MutableStateFlow<DefaultNetworkProbeResult?>(null)
    val endpointResult = endpointState.asStateFlow()
    private val probing = MutableStateFlow(false)
    val isProbing = probing.asStateFlow()

    fun check() {
        if (state.value == DiagnosisState.Checking) return
        state.value = DiagnosisState.Checking
        // An endpoint result describes the network it ran on. A new check may be on another one, and
        // showing the old answer beside the new verdict would contradict it.
        endpointState.value = null
        viewModelScope.launch {
            val evidence = withContext(io) { readEvidence() }
            state.value = DiagnosisState.Finished(evidence)
        }
    }

    fun checkEndpoint() {
        if (!probing.compareAndSet(false, true)) return
        endpointState.value = null
        viewModelScope.launch {
            try {
                endpointState.value = withContext(io) { runProbe() }
            } finally {
                probing.value = false
            }
        }
    }
}
