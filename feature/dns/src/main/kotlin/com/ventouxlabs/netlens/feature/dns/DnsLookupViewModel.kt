package com.ventouxlabs.netlens.feature.dns

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.ventouxlabs.netlens.core.data.dao.DnsHistoryDao
import com.ventouxlabs.netlens.core.data.model.DnsHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.DnsQueryOptions
import com.ventouxlabs.netlens.feature.dns.engine.DnsResolver
import com.ventouxlabs.netlens.feature.dns.model.DnsError
import com.ventouxlabs.netlens.feature.dns.model.DnsLookupUiState
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import javax.inject.Inject

@HiltViewModel
class DnsLookupViewModel @Inject constructor(
    private val dnsResolver: DnsResolver,
    private val dnsHistoryDao: DnsHistoryDao,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val restored = savedState.get<ArrayList<String>>(OPENED_QUERY)
    private var initialDomain = restored?.get(0)
    private val _state = MutableStateFlow(
        restored?.let { DnsLookupUiState(domain = it[1], selectedTypes = knownTypes(it.drop(2))) }
            ?: DnsLookupUiState(),
    )
    val state: StateFlow<DnsLookupUiState> = _state.asStateFlow()

    private var lookupJob: Job? = null

    fun applyInitialDomain(domain: String) {
        if (domain == initialDomain && savedState.contains(OPENED_QUERY)) return
        initialDomain = domain
        onDomainChanged(domain)
    }

    fun runQuery(options: DnsQueryOptions): Boolean {
        if (!com.ventouxlabs.netlens.core.network.HostName.canRun(options.domain) ||
            !com.ventouxlabs.netlens.feature.dns.engine.isValidDnsName(options.domain) ||
            knownTypes(options.recordTypes).size != options.recordTypes.size || !openQuery(options)
        ) return false
        lookup()
        return true
    }

    fun openQuery(options: DnsQueryOptions): Boolean {
        if (_state.value.isLoading) return false
        val selected = knownTypes(options.recordTypes)
        if (selected.isEmpty()) return false
        _state.value = DnsLookupUiState(domain = options.domain, selectedTypes = selected)
        rememberOpenedQuery()
        return true
    }

    fun onDomainChanged(domain: String) {
        _state.update { it.copy(domain = domain) }
        if (savedState.contains(OPENED_QUERY)) rememberOpenedQuery()
    }

    fun onTypeToggled(type: DnsRecordType) {
        _state.update { current ->
            val updated = if (type in current.selectedTypes) {
                current.selectedTypes - type
            } else {
                current.selectedTypes + type
            }
            current.copy(selectedTypes = updated)
        }
        if (savedState.contains(OPENED_QUERY)) rememberOpenedQuery()
    }

    fun onDetailsToggled(type: DnsRecordType) {
        _state.update { current ->
            val updated = if (type in current.expandedTypes) {
                current.expandedTypes - type
            } else {
                current.expandedTypes + type
            }
            current.copy(expandedTypes = updated)
        }
    }

    private fun rememberOpenedQuery() {
        val current = _state.value
        savedState[OPENED_QUERY] = arrayListOf(initialDomain.orEmpty(), current.domain).apply {
            addAll(current.selectedTypes.map { it.name })
        }
    }

    private fun knownTypes(names: Collection<String>) =
        DnsRecordType.entries.filterTo(mutableSetOf()) { it.name in names }

    internal fun buildExportText(text: (DnsText) -> String): String {
        val current = _state.value
        val sb = StringBuilder()
        sb.appendLine("DNS Lookup for ${current.domain}:")
        current.results.forEach { result ->
            sb.appendLine("--- ${result.type.name} Records ---")
            sb.appendLine(text(result.summary()))
            when (result) {
                is DnsTypeResult.TransportError -> result.message?.let { sb.appendLine(it) }
                is DnsTypeResult.Response -> sb.appendResponse(result, text)
            }
        }
        return sb.toString().trimEnd()
    }

    private fun StringBuilder.appendResponse(response: DnsTypeResult.Response, text: (DnsText) -> String) {
        appendLine(text(DnsText(R.string.dns_detail_server, listOf(response.server))))
        if (response.flags.isNotEmpty()) {
            appendLine(text(DnsText(R.string.dns_detail_flags, listOf(response.flags.joinToString(" ")))))
        }
        if ("tc" in response.flags) appendLine(text(DnsText(R.string.dns_summary_truncated)))
        response.answers.forEach { r ->
            // Records of another type, such as a CNAME in an A answer, are labelled.
            val label = if (r.typeLabel == response.type.displayName) "" else "${r.typeLabel}  "
            appendLine("${r.name}  $label${r.value}  TTL=${r.ttl}")
        }
        if (response.omittedAnswers > 0) {
            appendLine(text(DnsText(R.string.dns_records_omitted, listOf(response.omittedAnswers))))
        }
        if (response.authority.isNotEmpty()) {
            appendLine(text(DnsText(R.string.dns_detail_authority)))
            response.authority.forEach { r -> appendLine("${r.name}  ${r.typeLabel}  ${r.value}  TTL=${r.ttl}") }
        }
        if (response.omittedAuthority > 0) {
            appendLine(text(DnsText(R.string.dns_records_omitted, listOf(response.omittedAuthority))))
        }
    }

    fun lookup() {
        val current = _state.value
        val domain = current.domain.trim()
        if (domain.isBlank()) {
            _state.update { it.copy(error = DnsError.EmptyDomain) }
            return
        }
        if (current.selectedTypes.isEmpty()) {
            _state.update { it.copy(error = DnsError.NoTypes) }
            return
        }

        lookupJob?.cancel()
        _state.update {
            it.copy(
                isLoading = true,
                error = null,
                results = emptyList(),
                resultQuery = null,
                expandedTypes = emptySet(),
            )
        }
        val query = DnsQueryOptions(domain, current.selectedTypes.map { it.name }.toSet())
        lookupJob = viewModelScope.launch {
            dnsResolver.lookup(domain, current.selectedTypes)
                .onSuccess { results ->
                    // Nothing answered means there is no completed lookup to save or remember.
                    val answered = results.filterIsInstance<DnsTypeResult.Response>().filter { it.isAnswered }
                    _state.update {
                        it.copy(
                            isLoading = false,
                            results = results,
                            resultQuery = query.takeIf { answered.isNotEmpty() },
                        )
                    }
                    if (answered.isEmpty()) return@onSuccess
                    try {
                        dnsHistoryDao.insert(
                            DnsHistoryEntry(
                                query = domain,
                                recordType = answered.joinToString(",") { it.type.name },
                                resultsJson = Json.encodeToString(
                                    answered.flatMap { response ->
                                        response.requestedValues.map { "${response.type.name}: $it" }
                                    },
                                ),
                            ),
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
                .onFailure { throwable ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            error = DnsError.LookupFailed(throwable.message),
                        )
                    }
                }
        }
    }

    private companion object {
        const val OPENED_QUERY = "opened_dns_query"
    }
}
