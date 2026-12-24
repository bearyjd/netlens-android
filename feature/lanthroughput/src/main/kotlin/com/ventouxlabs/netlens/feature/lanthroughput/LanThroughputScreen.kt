package com.ventouxlabs.netlens.feature.lanthroughput

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.iperf.RefusalReason
import com.ventouxlabs.netlens.core.iperf.ThroughputDirection
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.withTabularFigures
import com.ventouxlabs.netlens.feature.lanthroughput.model.LanThroughputUiState
import com.ventouxlabs.netlens.feature.lanthroughput.model.RunState

@Composable
fun LanThroughputScreen(
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LanThroughputViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The test is foreground-only: leaving the screen's visible state stops the traffic.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.stopForBackground() }

    LanThroughputContent(
        state = state,
        onBack = onBack,
        onHost = viewModel::setHost,
        onPort = viewModel::setPort,
        onSeconds = viewModel::setSeconds,
        onDirection = viewModel::setDirection,
        onStart = viewModel::start,
        onCancel = viewModel::cancel,
        onRecheckLocalNetwork = viewModel::refreshLocalNetworkAccess,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanThroughputContent(
    state: LanThroughputUiState,
    onBack: () -> Unit = {},
    onHost: (String) -> Unit = {},
    onPort: (String) -> Unit = {},
    onSeconds: (Int) -> Unit = {},
    onDirection: (ThroughputDirection) -> Unit = {},
    onStart: () -> Unit = {},
    onCancel: () -> Unit = {},
    onRecheckLocalNetwork: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lanthroughput_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.navigate_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            // Above the scrolling form, so it is in view although Start is at the bottom.
            if (state.localNetworkBlocked) {
                LocalNetworkBlockedNotice(
                    onRecheck = onRecheckLocalNetwork,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            Column(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.lanthroughput_intro), style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(R.string.lanthroughput_server_command),
                    style = technicalStyle(MaterialTheme.typography.bodyLarge),
                )

                val technical = technicalStyle(MaterialTheme.typography.bodyLarge)
                OutlinedTextField(
                    value = state.host,
                    onValueChange = onHost,
                    enabled = state.inputsEnabled,
                    singleLine = true,
                    label = { Text(stringResource(R.string.lanthroughput_label_host)) },
                    placeholder = { Text(stringResource(R.string.lanthroughput_hint_host), style = technical) },
                    textStyle = technical,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.port,
                    onValueChange = onPort,
                    enabled = state.inputsEnabled,
                    singleLine = true,
                    label = { Text(stringResource(R.string.lanthroughput_label_port)) },
                    textStyle = technical,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(stringResource(R.string.lanthroughput_label_direction), style = MaterialTheme.typography.labelLarge)
                val directions = ThroughputDirection.entries
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    directions.forEachIndexed { index, direction ->
                        SegmentedButton(
                            selected = state.direction == direction,
                            onClick = { onDirection(direction) },
                            enabled = state.inputsEnabled,
                            shape = SegmentedButtonDefaults.itemShape(index, directions.size),
                        ) {
                            Text(
                                stringResource(
                                    if (direction == ThroughputDirection.UPLOAD) {
                                        R.string.lanthroughput_direction_upload
                                    } else {
                                        R.string.lanthroughput_direction_download
                                    },
                                ),
                            )
                        }
                    }
                }

                Text(stringResource(R.string.lanthroughput_label_duration), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanThroughputUiState.DURATIONS.forEach { seconds ->
                        FilterChip(
                            selected = state.seconds == seconds,
                            onClick = { onSeconds(seconds) },
                            enabled = state.inputsEnabled,
                            label = { Text(stringResource(R.string.lanthroughput_duration_seconds, seconds)) },
                        )
                    }
                }

                when (state.run) {
                    RunState.Running, RunState.Stopping -> {
                        Text(
                            stringResource(
                                if (state.run == RunState.Stopping) {
                                    R.string.lanthroughput_status_stopping
                                } else {
                                    R.string.lanthroughput_status_running
                                },
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = state.run == RunState.Running,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.lanthroughput_button_cancel)) }
                    }
                    else -> Button(onClick = onStart, enabled = state.supported, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.lanthroughput_button_start))
                    }
                }

                RunOutcome(state.run)
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun RunOutcome(run: RunState) {
    when (run) {
        RunState.Idle, RunState.Running, RunState.Stopping -> Unit
        is RunState.Done -> Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(
                        if (run.direction == ThroughputDirection.UPLOAD) {
                            R.string.lanthroughput_result_title_upload
                        } else {
                            R.string.lanthroughput_result_title_download
                        },
                        run.host,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    stringResource(R.string.lanthroughput_result_speed, run.megabitsPerSecond),
                    style = MaterialTheme.typography.displaySmall.withTabularFigures().copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    stringResource(R.string.lanthroughput_result_detail, formatBytes(run.bytes), run.seconds),
                    style = MaterialTheme.typography.bodyMedium.withTabularFigures(),
                )
            }
        }
        RunState.Cancelled -> Message(stringResource(R.string.lanthroughput_status_cancelled))
        RunState.Busy -> Message(stringResource(R.string.lanthroughput_busy))
        RunState.Unsupported -> Message(stringResource(R.string.lanthroughput_unsupported))
        is RunState.Failed -> Message(stringResource(R.string.lanthroughput_failed, run.code))
        is RunState.Refused -> Message(stringResource(run.reason.messageRes()))
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** JetBrains Mono (the labelSmall family) for addresses and the server command; Inter elsewhere. */
@Composable
private fun technicalStyle(base: TextStyle): TextStyle =
    base.copy(fontFamily = MaterialTheme.typography.labelSmall.fontFamily)

@Composable
private fun formatBytes(bytes: Long): String =
    if (bytes >= 1_000_000L) {
        stringResource(R.string.lanthroughput_unit_bytes_mb, bytes / 1_000_000.0)
    } else {
        stringResource(R.string.lanthroughput_unit_bytes_kb, bytes / 1_000.0)
    }

private fun RefusalReason.messageRes(): Int = when (this) {
    RefusalReason.INVALID_ADDRESS -> R.string.lanthroughput_refused_invalid_address
    RefusalReason.NOT_PRIVATE_ADDRESS -> R.string.lanthroughput_refused_not_private
    RefusalReason.INVALID_PORT -> R.string.lanthroughput_refused_port
    RefusalReason.INVALID_DURATION -> R.string.lanthroughput_refused_duration
    RefusalReason.NO_WIFI_NETWORK -> R.string.lanthroughput_refused_no_wifi
    RefusalReason.VPN_ACTIVE -> R.string.lanthroughput_refused_vpn
    RefusalReason.NOT_ON_WIFI_SUBNET -> R.string.lanthroughput_refused_not_on_subnet
    RefusalReason.NOT_A_HOST_ADDRESS -> R.string.lanthroughput_refused_not_host
}
