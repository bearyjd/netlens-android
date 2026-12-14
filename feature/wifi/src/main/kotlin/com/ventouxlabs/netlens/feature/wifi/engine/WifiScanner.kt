package com.ventouxlabs.netlens.feature.wifi.engine

import kotlinx.coroutines.flow.Flow
import com.ventouxlabs.netlens.feature.wifi.model.ConnectedWifiInfo
import com.ventouxlabs.netlens.feature.wifi.model.WifiScanSnapshot

interface WifiScanner {

    /**
     * Requests one refresh and reports how it ended. The flow then stays open and may emit again
     * when the platform scans on its own.
     */
    fun scan(): Flow<WifiScanSnapshot>

    fun observeConnected(): Flow<ConnectedWifiInfo?>
}
