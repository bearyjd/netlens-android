package com.ventouxlabs.netlens.feature.wifi

/*
 * Labels for the JVM ViewModel tests, which cannot load resources. ExportTextResourcesTest checks
 * the real strings.
 */
internal val testWifiExportLabels = WifiExportLabels(
    heading = "WiFi Analyzer Results:",
    connected = "Connected: %1\$s (%2\$sdBm, %3\$sMbps)",
    networksFound = "Networks found: %1\$s",
    captured = "Captured: %1\$s",
    timeUnknown = "time unknown",
    earlierResults = "Earlier results",
    bandHeading = "--- %1\$s ---",
    network = "%1\$s  Ch %2\$s  %3\$sdBm  %4\$s",
    hiddenSsid = "(hidden)",
)

internal val testSurveyExportLabels = SurveyExportLabels(
    heading = "Wi-Fi coverage survey: %1\$s",
    unnamed = "(unnamed)",
    points = "Points: %1\$s",
    weakSpots = "Weak spots (%1\$s): %2\$s",
    point = "%1\$s  %2\$s dBm  (min %3\$s / max %4\$s, %5\$s samples)  Ch %6\$s  %7\$s Mbps",
    accessPoint = "  AP %1\$s",
)
