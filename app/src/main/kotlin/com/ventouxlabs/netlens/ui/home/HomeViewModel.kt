package com.ventouxlabs.netlens.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.LanScanHistoryDao
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.network.NetworkMonitor
import com.ventouxlabs.netlens.core.network.VpnState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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

    val uiState: StateFlow<HomeUiState> = combine(
        networkMonitor.isOnline,
        networkMonitor.vpnState,
        userPreferencesRepository.favoriteToolRoutes,
        userPreferencesRepository.recentToolRoutes,
        lanScanHistoryDao.getRecent(1).map { it.isNotEmpty() }.distinctUntilChanged(),
    ) { online, vpn, favorites, recents, hasSavedLanScan ->
        val iface = if (online) networkInterfaceProvider.getActiveNetworkInterface() else null
        HomeUiState(
            isConnected = online,
            isVpnActive = vpn !is VpnState.None,
            localIp = iface?.ip,
            interfaceLabel = iface?.label,
            gatewayIp = iface?.gateway,
            favoriteRoutes = favorites,
            recentRoutes = recents,
            startHere = startHereTool(homeConnection(online, iface), hasSavedLanScan),
        )
    }.combine(_searchQuery) { state, query ->
        state.copy(searchQuery = query)
    }.combine(_isEditingFavorites) { state, editing ->
        state.copy(isEditingFavorites = editing)
    }.flowOn(Dispatchers.IO)
    .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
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
