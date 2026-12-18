package com.ventouxlabs.netlens.feature.tls

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.TlsHistoryDao
import com.ventouxlabs.netlens.core.data.preferences.SavedTlsTarget
import com.ventouxlabs.netlens.core.data.preferences.SavedTlsTargetRepository
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import com.ventouxlabs.netlens.feature.tls.engine.isValidTlsHost
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The hosts TLS Inspector offers under its host field: the last host inspected and saved targets,
 * with no gateway (a router rarely serves TLS). Every value is validated and flattened here, where
 * it enters state. A saved target carries its port; the last host does not.
 */
@HiltViewModel
class TlsSuggestionsViewModel internal constructor(
    lastHost: Flow<String?>,
    saved: Flow<List<SavedTlsTarget>>,
) : ViewModel() {
    @Inject
    constructor(
        history: TlsHistoryDao,
        saved: SavedTlsTargetRepository,
    ) : this(
        lastHost = history.getRecent(1).map { it.firstOrNull()?.host },
        saved = saved.targets,
    )

    val sources: StateFlow<HostSuggestionSources> = combine(
        lastHost.catchStorage(null),
        saved.catchStorage(emptyList()),
    ) { last, saved ->
        HostSuggestionSources(
            last = last?.let(::usable),
            saved = saved.mapNotNull { target ->
                val host = usable(target.options.host) ?: return@mapNotNull null
                val port = target.options.port.takeIf { it in 1..MAX_PORT } ?: return@mapNotNull null
                NamedHost(DisplayText.flatten(target.name)?.takeIf { it.isNotBlank() } ?: host, host, port)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HostSuggestionSources())

    // Suggestions are optional, so a damaged store (an IOException, a Room error, a missing key in
    // a saved target) costs the chips from that source and never the screen. Cancellation still
    // propagates.
    private fun <T> Flow<T>.catchStorage(fallback: T): Flow<T> =
        catch { error -> if (error is CancellationException) throw error else emit(fallback) }

    /** A host worth offering: a bare host that TLS Inspector itself would accept when Inspect is pressed. */
    private fun usable(host: String): String? =
        host.takeIf { it.length <= MAX_HOST_INPUT }
            ?.let(HostName::sanitize)
            ?.takeIf(::isValidTlsHost)

    private companion object {
        // Bounds the text the host patterns see; a longer value is not a hostname anyway.
        const val MAX_HOST_INPUT = 253
        const val MAX_PORT = 65_535
    }
}
