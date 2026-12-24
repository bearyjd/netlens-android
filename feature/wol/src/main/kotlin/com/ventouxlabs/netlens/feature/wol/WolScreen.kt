package com.ventouxlabs.netlens.feature.wol

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.data.model.WolTarget
import com.ventouxlabs.netlens.core.ui.LocalNetworkBlockedNotice
import com.ventouxlabs.netlens.core.ui.resolve
import com.ventouxlabs.netlens.feature.wol.model.WolUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WolScreen(
    onBack: () -> Unit = {},
    initialMac: String? = null,
    initialBroadcastIp: String? = null,
    viewModel: WolViewModel = hiltViewModel(),
) {
    val listState = rememberLazyListState()
    LaunchedEffect(initialMac, initialBroadcastIp) {
        // A MAC can also arrive by link while this screen is open and scrolled down.
        if (initialMac != null && viewModel.prefillMac(initialMac, initialBroadcastIp)) listState.scrollToItem(0)
    }
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val statusMessage = uiState.lastSentStatus?.resolve()
    val errorMessage = uiState.error?.resolve()

    LaunchedEffect(statusMessage) {
        statusMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatus()
        }
    }

    LaunchedEffect(errorMessage) {
        errorMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.wol_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = viewModel::showAddDialog) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.wol_cd_add_target))
            }
        },
    ) { padding ->
        val quickSend: LazyListScope.() -> Unit = {
            item {
                Text(
                    text = stringResource(R.string.wol_label_quick_send),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = if (initialMac != null) 8.dp else 0.dp, bottom = 4.dp),
                )
            }

            item {
                ManualSendSection(
                    macInput = uiState.macInput,
                    broadcastIp = uiState.broadcastIp,
                    port = uiState.port,
                    onMacChanged = viewModel::onMacInputChanged,
                    onBroadcastIpChanged = viewModel::onBroadcastIpChanged,
                    onPortChanged = { text ->
                        text.toIntOrNull()?.let { viewModel.onPortChanged(it) }
                    },
                    onSend = {
                        viewModel.sendWol(
                            uiState.macInput,
                            uiState.broadcastIp,
                            uiState.port,
                        )
                    },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            // Outside the list, so it is in view wherever the tapped Send button was.
            if (uiState.localNetworkBlocked) {
                LocalNetworkBlockedNotice(
                    onRecheck = viewModel::refreshLocalNetworkAccess,
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .verticalScroll(rememberScrollState()),
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Opened for one device: its filled-in form goes first, not below every saved target,
                // where the nearest Send button would wake a different machine.
                if (initialMac != null) quickSend()

                item {
                    Text(
                        text = stringResource(R.string.wol_label_saved_targets),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }

                if (uiState.savedTargets.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.wol_empty_state),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }

                items(
                    items = uiState.savedTargets,
                    key = { it.id },
                ) { target ->
                    WolTargetCard(
                        target = target,
                        onSend = { viewModel.sendWolToTarget(target) },
                        onEdit = { viewModel.editTarget(target) },
                        onDelete = { viewModel.deleteTarget(target) },
                    )
                }

                if (initialMac == null) {
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                    quickSend()
                }

                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }

    if (uiState.showAddDialog) TargetDialog(uiState, viewModel)
}

/** Where the dialog's parts are placed: in a dialog window, except under test. */
internal typealias DialogFrame = @Composable (
    onDismiss: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) -> Unit

// By default the dialog keeps its height when the keyboard opens, which hides the buttons on a small
// screen or with large text. Padding for the insets makes it shrink instead, and the fields scroll.
// Not before Android 12: Compose UI 1.7 gives such a dialog a window with no scrim there, and a tap
// outside no longer closes it.
private val padsForKeyboard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val AlertDialogFrame: DialogFrame = { onDismiss, title, text, confirmButton, dismissButton ->
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = if (padsForKeyboard) Modifier.safeDrawingPadding() else Modifier,
        properties = DialogProperties(decorFitsSystemWindows = !padsForKeyboard),
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}

/**
 * The add or edit dialog, wired to the ViewModel. A Robolectric Compose test never goes idle with a
 * text field in a dialog window, so tests pass a [frame] that lays the same parts out inline.
 */
@Composable
internal fun TargetDialog(
    uiState: WolUiState,
    viewModel: WolViewModel,
    frame: DialogFrame = AlertDialogFrame,
) {
    val isEditing = uiState.editingTarget != null
    val canSave = uiState.addLabel.isNotBlank() && uiState.addMac.isNotBlank() &&
        uiState.isAddBroadcastIpValid && uiState.isAddPortValid
    frame(
        viewModel::hideAddDialog,
        { Text(stringResource(if (isEditing) R.string.wol_dialog_title_edit else R.string.wol_dialog_title_add)) },
        {
            TargetFields(
                uiState = uiState,
                onLabelChanged = viewModel::onAddLabelChanged,
                onMacChanged = viewModel::onAddMacChanged,
                onBroadcastIpChanged = viewModel::onAddBroadcastIpChanged,
                onPortChanged = viewModel::onAddPortChanged,
            )
        },
        {
            TextButton(
                onClick = onClick@{
                    val port = uiState.addPort.toIntOrNull() ?: return@onClick
                    if (isEditing) {
                        viewModel.updateTarget(uiState.addLabel, uiState.addMac, uiState.addBroadcastIp, port)
                    } else {
                        viewModel.saveTarget(uiState.addLabel, uiState.addMac, uiState.addBroadcastIp, port)
                    }
                },
                enabled = canSave,
            ) {
                Text(stringResource(if (isEditing) R.string.wol_button_update else R.string.wol_button_save))
            }
        },
        {
            TextButton(onClick = viewModel::hideAddDialog) {
                Text(stringResource(R.string.wol_button_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WolTargetCard(
    target: WolTarget,
    onSend: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val color by animateColorAsState(
                targetValue = when (dismissState.targetValue) {
                    SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                    else -> Color.Transparent
                },
                label = "swipe-bg",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, CardDefaults.shape)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.wol_cd_delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        enableDismissFromStartToEnd = false,
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = target.label,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = target.macAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${target.broadcastIp}:${target.port}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.wol_cd_edit_target),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onSend) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.wol_cd_send_magic_packet),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ManualSendSection(
    macInput: String,
    broadcastIp: String,
    port: Int,
    onMacChanged: (String) -> Unit,
    onBroadcastIpChanged: (String) -> Unit,
    onPortChanged: (String) -> Unit,
    onSend: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            MacAddressTextField(
                value = macInput,
                onValueChange = onMacChanged,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = broadcastIp,
                    onValueChange = onBroadcastIpChanged,
                    label = { Text(stringResource(R.string.wol_label_broadcast_ip)) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedTextField(
                    value = port.toString(),
                    onValueChange = onPortChanged,
                    label = { Text(stringResource(R.string.wol_label_port)) },
                    modifier = Modifier.width(80.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onSend,
                modifier = Modifier.fillMaxWidth(),
                enabled = macInput.isNotBlank(),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.wol_button_send_magic_packet))
            }
        }
    }
}

@Composable
private fun TargetFields(
    uiState: WolUiState,
    onLabelChanged: (String) -> Unit,
    onMacChanged: (String) -> Unit,
    onBroadcastIpChanged: (String) -> Unit,
    onPortChanged: (String) -> Unit,
) {
    // Scrolls so every field stays reachable at large font sizes and above the keyboard.
    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(
            value = uiState.addLabel,
            onValueChange = onLabelChanged,
            label = { Text(stringResource(R.string.wol_label_label)) },
            placeholder = { Text(stringResource(R.string.wol_placeholder_label)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        MacAddressTextField(
            value = uiState.addMac,
            onValueChange = onMacChanged,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = uiState.addBroadcastIp,
            onValueChange = onBroadcastIpChanged,
            label = { Text(stringResource(R.string.wol_label_broadcast_ip)) },
            isError = !uiState.isAddBroadcastIpValid,
            supportingText = if (uiState.isAddBroadcastIpValid) {
                null
            } else {
                { Text(stringResource(R.string.wol_error_invalid_broadcast_ip)) }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = uiState.addPort,
            onValueChange = onPortChanged,
            label = { Text(stringResource(R.string.wol_label_port)) },
            isError = !uiState.isAddPortValid,
            supportingText = if (uiState.isAddPortValid) {
                null
            } else {
                { Text(stringResource(R.string.wol_error_invalid_port)) }
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

private fun sanitizeMacHex(input: String): String =
    input.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        .uppercase()
        .take(12)

private val MacAddressVisualTransformation = VisualTransformation { text ->
    val raw = text.text.take(12)
    val formatted = raw.chunked(2).joinToString(":")
    val offsetMapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            val clamped = offset.coerceIn(0, raw.length)
            return if (clamped <= 0) 0 else clamped + (clamped - 1) / 2
        }

        override fun transformedToOriginal(offset: Int): Int {
            val clamped = offset.coerceIn(0, formatted.length)
            return if (clamped <= 0) 0 else (clamped - clamped / 3).coerceIn(0, raw.length)
        }
    }
    TransformedText(AnnotatedString(formatted), offsetMapping)
}

@Composable
private fun MacAddressTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rawValue = sanitizeMacHex(value)
    OutlinedTextField(
        value = rawValue,
        onValueChange = { input -> onValueChange(sanitizeMacHex(input)) },
        visualTransformation = MacAddressVisualTransformation,
        label = { Text(stringResource(R.string.wol_label_mac_address)) },
        placeholder = { Text(stringResource(R.string.wol_placeholder_mac)) },
        modifier = modifier,
        singleLine = true,
    )
}
