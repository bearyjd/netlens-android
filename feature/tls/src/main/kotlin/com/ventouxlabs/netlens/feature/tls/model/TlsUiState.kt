package com.ventouxlabs.netlens.feature.tls.model

sealed interface TlsUiState {
    data object Idle : TlsUiState
    data object Loading : TlsUiState
    data class Success(val result: TlsInspectResult) : TlsUiState
    /** Not inspected: the target is on the local network, which Android blocks for this app. */
    data object LocalNetworkBlocked : TlsUiState
    data class Error(val message: String) : TlsUiState
}
