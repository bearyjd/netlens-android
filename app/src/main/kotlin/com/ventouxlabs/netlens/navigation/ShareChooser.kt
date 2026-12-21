package com.ventouxlabs.netlens.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.network.SharedHost
import com.ventouxlabs.netlens.ui.theme.MonoFontFamily

@Composable
internal fun ShareChooser(original: SharedHost?, onRun: (ShareRun) -> Unit, onCancel: () -> Unit) {
    var host by rememberSaveable { mutableStateOf(original?.host.orEmpty()) }
    val choices = remember(host, original) { ShareRun.choices(host, original) }
    var selection by rememberSaveable { mutableStateOf(choices.firstOrNull()?.tool) }
    val selected = choices.find { it.tool == selection }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.share_title), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = host,
            onValueChange = { host = it.takeIf { value -> value.length <= 254 }.orEmpty() },
            label = { Text(stringResource(R.string.share_host)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFontFamily),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            isError = choices.isEmpty(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (choices.isEmpty()) {
            Text(stringResource(R.string.share_invalid), color = MaterialTheme.colorScheme.error)
        }
        Column(Modifier.selectableGroup()) {
            choices.forEach { choice ->
                val checked = choice == selected
                Row(
                    Modifier.fillMaxWidth().selectable(checked, role = Role.RadioButton) {
                        selection = choice.tool
                    }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = checked, onClick = null)
                    Text(choice.label(), Modifier.padding(start = 12.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) }
            Button(enabled = selected != null, onClick = { selected?.let(onRun) }) {
                Text(stringResource(R.string.share_run))
            }
        }
    }
}

@Composable
private fun ShareRun.label() = when (tool) {
    ShareTool.Ping -> stringResource(R.string.share_ping)
    ShareTool.Dns -> stringResource(R.string.share_dns)
    ShareTool.Tls -> stringResource(R.string.share_tls, options)
    ShareTool.Traceroute -> stringResource(R.string.share_traceroute)
    ShareTool.Whois -> stringResource(if (ShareRun.isIp(host)) R.string.share_reverse else R.string.share_whois)
}
