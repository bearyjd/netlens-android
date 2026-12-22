package com.ventouxlabs.netlens.feature.wifi.model

data class WifiNetwork(
    val ssid: String,
    val bssid: String,
    val frequency: Int,
    val channelNumber: Int,
    /** In MHz; 0 when Android reported a width this app does not know. */
    val channelWidth: Int,
    val level: Int,
    val security: String,
    val capabilities: String,
    /** `ScanResult.centerFreq0` and `centerFreq1`; 0 when not reported. */
    val centerFrequency0: Int = 0,
    val centerFrequency1: Int = 0,
)
