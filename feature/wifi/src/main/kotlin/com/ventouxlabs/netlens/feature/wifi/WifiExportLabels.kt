package com.ventouxlabs.netlens.feature.wifi

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/*
 * Localized export text, resolved by the screen and filled in by the ViewModels. Every placeholder
 * is `%n$s` and takes an already formatted value, so numbers keep ASCII digits in any locale.
 */

/** Text of the network list export. */
data class WifiExportLabels(
    val heading: String,
    val connected: String,
    val networksFound: String,
    val captured: String,
    val timeUnknown: String,
    val earlierResults: String,
    val bandHeading: String,
    val network: String,
    val hiddenSsid: String,
)

/** Text of the coverage survey export. */
data class SurveyExportLabels(
    val heading: String,
    val unnamed: String,
    val points: String,
    val weakSpots: String,
    val point: String,
    val accessPoint: String,
)

@Composable
internal fun wifiExportLabels() = WifiExportLabels(
    heading = stringResource(R.string.wifi_export_heading),
    connected = stringResource(R.string.wifi_export_connected),
    networksFound = stringResource(R.string.wifi_export_networks_found),
    captured = stringResource(R.string.wifi_export_captured),
    timeUnknown = stringResource(R.string.wifi_export_time_unknown),
    earlierResults = stringResource(R.string.wifi_export_earlier_results),
    bandHeading = stringResource(R.string.wifi_export_band_heading),
    network = stringResource(R.string.wifi_export_network),
    hiddenSsid = stringResource(R.string.wifi_hidden_ssid),
)

@Composable
internal fun surveyExportLabels() = SurveyExportLabels(
    heading = stringResource(R.string.wifi_export_survey_heading),
    unnamed = stringResource(R.string.wifi_export_unnamed),
    points = stringResource(R.string.wifi_export_survey_points),
    weakSpots = stringResource(R.string.wifi_export_survey_weak_spots),
    point = stringResource(R.string.wifi_export_survey_point),
    accessPoint = stringResource(R.string.wifi_export_survey_access_point),
)
