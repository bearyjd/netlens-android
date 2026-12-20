package com.ventouxlabs.netlens.core.ui

import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

enum class HostSuggestionKind { GATEWAY, LAST, SAVED }

/** [host] is what a tap fills in; [name] is the user's own name for a saved target. */
data class HostSuggestion(
    val host: String,
    val kind: HostSuggestionKind,
    val name: String? = null,
    /** Set when the source remembers a port the tool has a separate field for (a saved TLS target). */
    val port: Int? = null,
)

data class NamedHost(val name: String, val host: String, val port: Int? = null)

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
    // The typed host hides a suggestion for the same host, but a saved target on another port is a
    // different target and stays.
    val taken = hashSetOf(current.trim().lowercase())
    val out = ArrayList<HostSuggestion>()
    fun offer(suggestion: HostSuggestion) {
        val key = suggestion.host.lowercase() + (suggestion.port?.let { ":$it" }.orEmpty())
        val typed = suggestion.port == null && suggestion.host.lowercase() in taken
        if (out.size < limit && !typed && taken.add(key)) out += suggestion
    }
    sources.gateway?.let { offer(HostSuggestion(it, HostSuggestionKind.GATEWAY)) }
    sources.last?.let { offer(HostSuggestion(it, HostSuggestionKind.LAST)) }
    sources.saved.forEach { offer(HostSuggestion(it.host, HostSuggestionKind.SAVED, it.name, it.port)) }
    return out
}

/** Chips that only fill the host field: nothing runs until the person starts the tool. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostSuggestionChips(
    suggestions: List<HostSuggestion>,
    onPick: (HostSuggestion) -> Unit,
    onPaste: (String) -> Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AssistChip(
            enabled = enabled,
            label = { Text(stringResource(R.string.host_paste)) },
            onClick = {
                // Read plain text only on tap. Never dereference a clipboard URI.
                val text = try {
                    context.getSystemService(ClipboardManager::class.java)?.primaryClip
                        ?.takeIf { it.itemCount == 1 }?.getItemAt(0)?.text
                        ?.takeIf { it.length <= 512 }?.toString()
                } catch (_: SecurityException) {
                    null
                }
                if (text == null || !onPaste(text)) {
                    Toast.makeText(context, R.string.host_paste_invalid, Toast.LENGTH_SHORT).show()
                }
            },
        )
        suggestions.forEach { suggestion ->
            val target = suggestion.host + suggestion.port?.let { ":$it" }.orEmpty()
            val label = when (suggestion.kind) {
                HostSuggestionKind.GATEWAY -> stringResource(R.string.host_suggestion_gateway, target)
                HostSuggestionKind.SAVED -> suggestion.name ?: target
                HostSuggestionKind.LAST -> target
            }
            // A saved NAME is the person's own text, so it keeps the body face; a bare host or IP is a
            // technical value and uses the theme's mono label style.
            val style = if (suggestion.kind == HostSuggestionKind.LAST) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.labelLarge
            }
            val speech = if (suggestion.kind == HostSuggestionKind.SAVED) {
                stringResource(R.string.host_suggestion_saved_cd, label, target)
            } else {
                label
            }
            AssistChip(
                onClick = { onPick(suggestion) },
                enabled = enabled,
                label = { Text(label, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.semantics { contentDescription = speech },
            )
        }
    }
}
