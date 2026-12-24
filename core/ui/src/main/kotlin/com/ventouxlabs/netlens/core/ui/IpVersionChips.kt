package com.ventouxlabs.netlens.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ventouxlabs.netlens.core.network.IpVersion

/** The choice between a name's IPv4 and IPv6 addresses, for tools that ping. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IpVersionChips(
    selected: IpVersion,
    onSelect: (IpVersion) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IpVersion.entries.forEach { version ->
            FilterChip(
                selected = version == selected,
                onClick = { onSelect(version) },
                enabled = enabled,
                label = {
                    Text(
                        stringResource(
                            when (version) {
                                IpVersion.AUTOMATIC -> R.string.ip_version_automatic
                                IpVersion.IPV4 -> R.string.ip_version_4
                                IpVersion.IPV6 -> R.string.ip_version_6
                            },
                        ),
                    )
                },
            )
        }
    }
}
