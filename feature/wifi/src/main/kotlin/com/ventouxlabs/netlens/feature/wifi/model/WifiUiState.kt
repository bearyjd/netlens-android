package com.ventouxlabs.netlens.feature.wifi.model

data class WifiUiState(
    val networks: List<WifiNetwork> = emptyList(),
    val connectedInfo: ConnectedWifiInfo? = null,
    val refreshStatus: RefreshStatus = RefreshStatus.IDLE,
    /** Counts requested refreshes, so two identical outcomes in a row are still two events. */
    val refreshId: Int = 0,
    val selectedBand: WifiBand = WifiBand.ALL,
    /** When Android captured [networks]; null when it did not say or there are none. */
    val capturedAtMs: Long? = null,
    val permissionGranted: Boolean = false,
    val selectedTab: WifiTab = WifiTab.NETWORKS,
) {
    val isScanning: Boolean get() = refreshStatus == RefreshStatus.RUNNING

    /** [networks] is on screen but does not come from a successful latest refresh. */
    val showsEarlierResults: Boolean
        get() = networks.isNotEmpty() && refreshStatus != RefreshStatus.SUCCEEDED
}

enum class RefreshStatus { IDLE, RUNNING, SUCCEEDED, FAILED }

enum class WifiTab { NETWORKS, SURVEY }
