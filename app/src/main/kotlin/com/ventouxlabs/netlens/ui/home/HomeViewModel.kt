package com.ventouxlabs.netlens.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.LanScanHistoryDao
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.network.NetworkMonitor
import com.ventouxlabs.netlens.core.network.VpnState
import com.ventouxlabs.netlens.navigation.ToolDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    networkMonitor: NetworkMonitor,
    private val networkInterfaceProvider: NetworkInterfaceProvider,
    private val userPreferencesRepository: UserPreferencesRepository,
    lanScanHistoryDao: LanScanHistoryDao,
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _isEditingFavorites = MutableStateFlow(false)

    private val network = combine(networkMonitor.isOnline, networkMonitor.vpnState) { online, vpn ->
        NetworkReading(
            online = online,
            vpnActive = vpn !is VpnState.None,
            activeInterface = if (online) networkInterfaceProvider.getActiveNetworkInterface() else null,
        )
    }.flowOn(Dispatchers.IO)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    val uiState: StateFlow<HomeUiState> = combine(
        network,
        userPreferencesRepository.favoriteToolRoutes,
        userPreferencesRepository.recentToolRoutes,
        _searchQuery,
        _isEditingFavorites,
    ) { reading, favorites, recents, query, editing ->
        HomeUiState(
            isConnected = reading.online,
            isVpnActive = reading.vpnActive,
            localIp = reading.activeInterface?.ip,
            interfaceLabel = reading.activeInterface?.label,
            gatewayIp = reading.activeInterface?.gateway,
            favoriteRoutes = favorites,
            recentRoutes = recents,
            searchQuery = query,
            isEditingFavorites = editing,
        )
    }.flowOn(Dispatchers.IO)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(),
        )

    /**
     * Kept apart from [uiState] so a slow or failing history read cannot hold up the rest of Home, and
     * so the suggestion is forgotten once Home stops collecting instead of being shown again when stale.
     */
    val startHere: StateFlow<ToolDestination?> = combine(
        network,
        lanScanHistoryDao.getRecent(1)
            .map<_, Boolean?> { it.isNotEmpty() }
            .onStart { emit(null) }
            .catch { emit(null) },
    ) { reading, hasLanScanHistory ->
        startHereTool(homeConnection(reading.online, reading.activeInterface), hasLanScanHistory)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000, replayExpirationMillis = 0),
        initialValue = null,
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun toggleFavorite(route: String) {
        viewModelScope.launch {
            userPreferencesRepository.toggleFavorite(route)
        }
    }

    fun setEditingFavorites(editing: Boolean) {
        _isEditingFavorites.value = editing
    }

    fun recordToolUsage(route: String) {
        viewModelScope.launch {
            userPreferencesRepository.recordToolUsage(route)
        }
    }
}

private data class NetworkReading(
    val online: Boolean,
    val vpnActive: Boolean,
    val activeInterface: NetworkInterfaceInfo?,
)
