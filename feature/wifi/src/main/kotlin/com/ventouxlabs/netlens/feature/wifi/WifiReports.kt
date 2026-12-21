package com.ventouxlabs.netlens.feature.wifi

import android.content.res.Resources
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.export.csvCell
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyApComparison
import com.ventouxlabs.netlens.feature.wifi.engine.SurveyComparison
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import java.text.DateFormat
import java.util.Date

// Stable column names and integer measurements for spreadsheets. Only typed numbers
// bypass csvCell so negative readings stay numeric without accepting untrusted formulas.
internal fun networkCsv(state: WifiUiState): String = buildString {
    append("ssid,frequency_mhz,channel,signal_dbm,security,captured_epoch_ms,earlier_results")
    for (network in state.networks) {
        append("\r\n")
        append(csvCell(network.ssid)).append(',')
        append(network.frequency).append(',').append(network.channelNumber).append(',')
        append(network.level).append(',').append(csvCell(network.security)).append(',')
        state.capturedAtMs?.let { append(it) }
        append(',').append(state.showsEarlierResults)
    }
}

internal fun comparisonCsv(result: SurveyComparison): String = buildString {
    append("earlier_survey,earlier_epoch_ms,later_survey,later_epoch_ms,skipped_repeated,unmatched,")
    append("spot,earlier_dbm,later_dbm,change_db,serving_ap")
    val prefix = listOf(
        csvCell(result.earlier.name), result.earlier.startedAt,
        csvCell(result.later.name), result.later.startedAt,
        result.ambiguousNames, result.unmatchedNames,
    ).joinToString(",")
    // Keep skipped counts even when there was no unique match.
    if (result.spots.isEmpty()) append("\r\n").append(prefix).append(",,,,,")
    for (spot in result.spots) {
        append("\r\n").append(prefix).append(',').append(csvCell(spot.label)).append(',')
        append(spot.earlierRssi).append(',').append(spot.laterRssi).append(',')
        append(spot.changeDb).append(',').append(spot.servingAp.name)
    }
}

internal fun SurveyApComparison.labelResource() = when (this) {
    SurveyApComparison.SAME -> R.string.wifi_survey_compare_same_ap
    SurveyApComparison.DIFFERENT -> R.string.wifi_survey_compare_different_ap
    SurveyApComparison.UNKNOWN -> R.string.wifi_survey_compare_unknown_ap
}

internal fun comparisonText(resources: Resources, result: SurveyComparison): String = buildString {
    val time = DateFormat.getDateTimeInstance()
    fun session(name: String, startedAt: Long): String {
        val safe = DisplayText.flatten(name) ?: resources.getString(R.string.wifi_survey_compare_unnamed)
        return resources.getString(R.string.wifi_survey_compare_session, "\u2068$safe\u2069", time.format(Date(startedAt)))
    }
    appendLine(resources.getString(R.string.wifi_survey_compare_title))
    appendLine(resources.getString(R.string.wifi_survey_compare_earlier, session(result.earlier.name, result.earlier.startedAt)))
    appendLine(resources.getString(R.string.wifi_survey_compare_later, session(result.later.name, result.later.startedAt)))
    appendLine(resources.getString(R.string.wifi_survey_compare_limits))
    if (result.spots.isEmpty()) appendLine(resources.getString(R.string.wifi_survey_compare_no_matches))
    if (result.ambiguousNames > 0) {
        appendLine(resources.getQuantityString(R.plurals.wifi_survey_compare_duplicates, result.ambiguousNames, result.ambiguousNames))
    }
    if (result.unmatchedNames > 0) {
        appendLine(resources.getQuantityString(R.plurals.wifi_survey_compare_unmatched, result.unmatchedNames, result.unmatchedNames))
    }
    for (spot in result.spots) {
        appendLine()
        appendLine(DisplayText.flatten(spot.label).orEmpty())
        appendLine(resources.getString(R.string.wifi_survey_compare_signal, spot.earlierRssi, spot.laterRssi, spot.changeDb))
        appendLine(resources.getString(spot.servingAp.labelResource()))
    }
}.trimEnd()
