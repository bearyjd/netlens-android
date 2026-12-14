package com.ventouxlabs.netlens.feature.dns.model

import com.ventouxlabs.netlens.core.data.preferences.DnsQueryOptions

sealed interface DnsError {
    data object EmptyDomain : DnsError
    data object NoTypes : DnsError
    data class LookupFailed(val message: String?) : DnsError
}

data class DnsLookupUiState(
    val domain: String = "",
    val selectedTypes: Set<DnsRecordType> = setOf(DnsRecordType.A, DnsRecordType.AAAA),
    val results: List<DnsTypeResult> = emptyList(),
    val isLoading: Boolean = false,
    val error: DnsError? = null,
    val resultQuery: DnsQueryOptions? = null,
    val expandedTypes: Set<DnsRecordType> = emptySet(),
)
