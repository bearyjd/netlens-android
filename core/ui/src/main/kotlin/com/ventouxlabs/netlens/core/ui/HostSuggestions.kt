package com.ventouxlabs.netlens.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

enum class HostSuggestionKind { GATEWAY, LAST, SAVED }

/** [host] is what a tap fills in; [name] is the user's own name for a saved target. */
data class HostSuggestion(val host: String, val kind: HostSuggestionKind, val name: String? = null)

data class NamedHost(val name: String, val host: String)

/**
 * Where suggestions come from. The caller validates and flattens every value before it gets here
 * (`HostName.sanitize`, `DisplayText.flatten`): this module only orders and renders.
 */
data class HostSuggestionSources(
    val gateway: String? = null,
    val last: String? = null,
    val saved: List<NamedHost> = emptyList(),
)

const val MAX_HOST_SUGGESTIONS = 5

/**
 * Gateway first (the usual first question on a bad network), then the last target, then saved
 * targets in the order given. A host appears once, under the first kind that offers it, and the
 * host already in the field is left out. Hosts compare case-insensitively.
 */
fun orderHostSuggestions(
    sources: HostSuggestionSources,
    current: String,
    limit: Int = MAX_HOST_SUGGESTIONS,
): List<HostSuggestion> {
    val taken = hashSetOf(current.trim().lowercase())
    val out = ArrayList<HostSuggestion>()
    fun offer(suggestion: HostSuggestion) {
        if (out.size < limit && taken.add(suggestion.host.lowercase())) out += suggestion
    }
    sources.gateway?.let { offer(HostSuggestion(it, HostSuggestionKind.GATEWAY)) }
    sources.last?.let { offer(HostSuggestion(it, HostSuggestionKind.LAST)) }
    sources.saved.forEach { offer(HostSuggestion(it.host, HostSuggestionKind.SAVED, it.name)) }
    return out
}

/** Chips that only fill the host field: nothing runs until the person starts the tool. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostSuggestionChips(
    suggestions: List<HostSuggestion>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (suggestions.isEmpty()) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        suggestions.forEach { suggestion ->
            val label = when (suggestion.kind) {
                HostSuggestionKind.GATEWAY -> stringResource(R.string.host_suggestion_gateway, suggestion.host)
                HostSuggestionKind.SAVED -> suggestion.name ?: suggestion.host
                HostSuggestionKind.LAST -> suggestion.host
            }
            AssistChip(
                onClick = { onPick(suggestion.host) },
                enabled = enabled,
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            )
        }
    }
}
