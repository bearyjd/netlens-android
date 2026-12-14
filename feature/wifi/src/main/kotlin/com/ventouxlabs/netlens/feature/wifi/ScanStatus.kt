package com.ventouxlabs.netlens.feature.wifi

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ventouxlabs.netlens.feature.wifi.model.RefreshStatus
import com.ventouxlabs.netlens.feature.wifi.model.WifiUiState
import kotlinx.coroutines.delay

@StringRes
private fun refreshStatusText(status: RefreshStatus, hasResults: Boolean): Int? = when (status) {
    RefreshStatus.IDLE -> null
    RefreshStatus.RUNNING ->
        if (hasResults) R.string.wifi_refresh_running_earlier else R.string.wifi_refresh_running
    RefreshStatus.SUCCEEDED -> R.string.wifi_refresh_succeeded
    RefreshStatus.FAILED ->
        if (hasResults) R.string.wifi_refresh_failed_earlier else R.string.wifi_refresh_failed
}

/** The refresh outcome and the age of the results, both as text. */
@Composable
internal fun ScanStatus(state: WifiUiState, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        refreshStatusText(state.refreshStatus, state.networks.isNotEmpty())?.let { text ->
            Text(
                text = stringResource(text),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.refreshStatus == RefreshStatus.FAILED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (state.networks.isNotEmpty()) {
            Text(
                text = captureTimeText(state.capturedAtMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun captureTimeText(capturedAtMs: Long?): String {
    if (capturedAtMs == null) return stringResource(R.string.wifi_capture_time_unknown)
    val context = LocalContext.current
    val nowMs by produceState(System.currentTimeMillis(), capturedAtMs) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val dateFlag = if (DateUtils.isToday(capturedAtMs)) 0 else DateUtils.FORMAT_SHOW_DATE
    return stringResource(
        R.string.wifi_captured_at,
        DateUtils.formatDateTime(context, capturedAtMs, DateUtils.FORMAT_SHOW_TIME or dateFlag),
        formatElapsed((nowMs - capturedAtMs).coerceAtLeast(0L)),
    )
}

internal fun formatElapsed(ms: Long): String {
    val totalSeconds = ms / 1000
    return when {
        totalSeconds < 60 -> "${totalSeconds}s"
        totalSeconds < 3600 -> "${totalSeconds / 60}m"
        else -> "${totalSeconds / 3600}h"
    }
}

/**
 * Speaks each refresh start and outcome once. A live region would stay silent when two refreshes
 * in a row end the same way before the screen redraws, which is what a throttled scan does.
 */
@Composable
internal fun RefreshAnnouncer(state: WifiUiState, announce: (String) -> Unit) {
    val textId = refreshStatusText(state.refreshStatus, state.networks.isNotEmpty()) ?: return
    val text = stringResource(textId)
    val event = "${state.refreshId}:${state.refreshStatus}"
    var announced by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(event) {
        if (announced != event) {
            announced = event
            announce(text)
        }
    }
}
