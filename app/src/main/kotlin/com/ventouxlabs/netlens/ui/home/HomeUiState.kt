package com.ventouxlabs.netlens.ui.home

import com.ventouxlabs.netlens.navigation.ToolDestination

data class HomeUiState(
    val isConnected: Boolean = false,
    val isVpnActive: Boolean = false,
    val localIp: String? = null,
    val interfaceLabel: String? = null,
    val gatewayIp: String? = null,
    val favoriteRoutes: Set<String> = emptySet(),
    val recentRoutes: List<String> = emptyList(),
    val searchQuery: String = "",
    val isEditingFavorites: Boolean = false,
    /** The suggested first tool; null when there is none or not enough is known yet. */
    val startHere: ToolDestination? = null,
)
