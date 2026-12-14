package com.ventouxlabs.netlens.feature.wifi.model

/** One answer from the platform about a refresh. */
data class WifiScanSnapshot(
    val networks: List<WifiNetwork>,
    /** Wall-clock time Android last saw any of [networks]; null when it did not say. */
    val capturedAtMs: Long?,
    /** False when the refresh failed or did not finish, so [networks] is Android's cache. */
    val refreshed: Boolean,
)
