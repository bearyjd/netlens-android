package com.ventouxlabs.netlens.feature.ipinfo.model

sealed interface IpInfoUiState {
    data object Loading : IpInfoUiState
    data object ConsentRequired : IpInfoUiState
    data class Success(
        val data: IpInfoResponse,
        /** The IPv6 address next to [data]; null when [data] itself is the IPv6 result. */
        val ipv6: Ipv6Status? = null,
        val reputation: ReputationResult? = null,
        val reputationLoading: Boolean = false,
        val reputationError: String? = null,
    ) : IpInfoUiState
    data class Error(val message: String) : IpInfoUiState
}

sealed interface Ipv6Status {
    data object Checking : Ipv6Status
    data object NotFound : Ipv6Status
    data class Found(val ip: String) : Ipv6Status
}
