package com.ventouxlabs.netlens.feature.ipinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.ventouxlabs.netlens.core.data.dao.IpInfoHistoryDao
import com.ventouxlabs.netlens.core.data.model.IpInfoHistoryEntry
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.feature.ipinfo.data.IpInfoRepository
import com.ventouxlabs.netlens.feature.ipinfo.data.ReputationClient
import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoUiState
import com.ventouxlabs.netlens.feature.ipinfo.model.Ipv6Status
import javax.inject.Inject
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.feature.ipinfo.model.IpInfoResponse
import com.ventouxlabs.netlens.feature.ipinfo.model.ReputationResult

@HiltViewModel
class IpInfoViewModel @Inject constructor(
    private val repository: IpInfoRepository,
    private val reputationClient: ReputationClient,
    private val ipInfoHistoryDao: IpInfoHistoryDao,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow<IpInfoUiState>(IpInfoUiState.Loading)
    val uiState: StateFlow<IpInfoUiState> = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            val consented = userPreferencesRepository.ipInfoConsentGranted.first()
            if (consented) {
                refresh()
            } else {
                _uiState.value = IpInfoUiState.ConsentRequired
            }
        }
    }

    fun grantConsent() {
        viewModelScope.launch {
            userPreferencesRepository.setIpInfoConsent(true)
            refresh()
        }
    }

    fun buildExportText(): String {
        val current = _uiState.value
        if (current !is IpInfoUiState.Success) return ""
        val d = current.data
        val sb = StringBuilder()
        sb.appendLine("IP Info for ${d.ip}:")
        (current.ipv6 as? Ipv6Status.Found)?.let { sb.appendLine("IPv6: ${it.ip}") }
        sb.appendLine("Hostname: ${d.hostname}")
        sb.appendLine("Org: ${d.orgName}")
        sb.appendLine("AS: ${d.asNumber}")
        sb.appendLine("Location: ${d.city}, ${d.region}, ${d.country}")
        sb.appendLine("Postal: ${d.postal}")
        sb.appendLine("Timezone: ${d.timezone}")
        sb.appendLine("Coordinates: ${d.latitude}, ${d.longitude}")
        return sb.toString().trimEnd()
    }

    fun refresh() {
        // A slow answer from an earlier refresh must not end up next to a newer one.
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.value = IpInfoUiState.Loading
            val ipv6Lookup = async { repository.fetchIpv6Info() }
            repository.fetchIpInfo()
                .onSuccess { response ->
                    // Not held back for IPv6, which can take until the timeout on a broken network.
                    val data = show(response, Ipv6Status.Checking)
                    launch { recordAndRate(data) }
                    val ipv6 = ipv6Lookup.await().getOrNull()
                    val status = if (ipv6 == null) Ipv6Status.NotFound else Ipv6Status.Found(clean(ipv6.ip))
                    val state = _uiState.value
                    if (state is IpInfoUiState.Success) _uiState.value = state.copy(ipv6 = status)
                }
                .onFailure { error ->
                    val ipv6 = ipv6Lookup.await().getOrNull()
                    if (ipv6 != null) {
                        recordAndRate(show(ipv6, ipv6 = null))
                    } else {
                        _uiState.value = IpInfoUiState.Error(
                            // A parse failure quotes the response body.
                            DisplayText.flatten(error.localizedMessage) ?: "Unknown error",
                        )
                    }
                }
        }
    }

    private fun show(response: IpInfoResponse, ipv6: Ipv6Status?): IpInfoResponse {
        // Flattened before any use: screen, copy, share, History and the next lookup.
        val data = response.flattened()
        _uiState.value = IpInfoUiState.Success(data, ipv6)
        return data
    }

    private suspend fun recordAndRate(data: IpInfoResponse) {
        ipInfoHistoryDao.insert(
            IpInfoHistoryEntry(
                ip = data.ip,
                isp = data.orgName.ifBlank { null },
                org = data.org.ifBlank { null },
                countryCode = data.country.ifBlank { null },
                city = data.city.ifBlank { null },
                isVpn = false,
            ),
        )
        fetchReputation(data.ip)
    }

    fun saveApiKey(key: String) {
        viewModelScope.launch {
            userPreferencesRepository.setAbuseIpDbApiKey(key.trim())
            val current = _uiState.value
            if (current is IpInfoUiState.Success && key.isNotBlank()) {
                fetchReputation(current.data.ip)
            }
        }
    }

    private suspend fun fetchReputation(ip: String) {
        val apiKey = userPreferencesRepository.abuseIpDbApiKey.first()
        if (apiKey.isBlank()) return
        val current = _uiState.value
        if (current !is IpInfoUiState.Success) return
        _uiState.value = current.copy(reputationLoading = true, reputationError = null)
        reputationClient.checkReputation(ip, apiKey)
            .onSuccess { received ->
                val result = received.flattened()
                val state = _uiState.value
                if (state is IpInfoUiState.Success) {
                    _uiState.value = state.copy(reputation = result, reputationLoading = false)
                }
            }
            .onFailure { error ->
                val state = _uiState.value
                if (state is IpInfoUiState.Success) {
                    _uiState.value = state.copy(
                        reputationLoading = false,
                        reputationError = DisplayText.flatten(error.localizedMessage) ?: "Reputation check failed",
                    )
                }
            }
    }

    private fun IpInfoResponse.flattened() = IpInfoResponse(
        ip = clean(ip),
        hostname = clean(hostname),
        city = clean(city),
        region = clean(region),
        country = clean(country),
        loc = clean(loc),
        org = clean(org),
        postal = clean(postal),
        timezone = clean(timezone),
    )

    private fun ReputationResult.flattened() = copy(
        usageType = clean(usageType),
        isp = clean(isp),
        domain = clean(domain),
    )

    private fun clean(value: String): String = DisplayText.flatten(value).orEmpty()
}
