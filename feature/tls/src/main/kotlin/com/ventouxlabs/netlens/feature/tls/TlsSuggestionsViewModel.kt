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
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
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
 * it enters state. Only the host is offered: the port field is left as the person set it.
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
            last = last?.let(HostName::sanitize),
            saved = saved.mapNotNull { target ->
                val host = HostName.sanitize(target.options.host) ?: return@mapNotNull null
                NamedHost(DisplayText.flatten(target.name)?.takeIf { it.isNotBlank() } ?: host, host)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HostSuggestionSources())

    private fun <T> Flow<T>.catchStorage(fallback: T): Flow<T> =
        catch { error -> if (error is IOException) emit(fallback) else throw error }
}
