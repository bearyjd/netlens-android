package com.ventouxlabs.netlens.feature.dns

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.DnsHistoryDao
import com.ventouxlabs.netlens.core.data.preferences.SavedDnsQuery
import com.ventouxlabs.netlens.core.data.preferences.SavedDnsQueryRepository
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import com.ventouxlabs.netlens.feature.dns.engine.isValidDnsName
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
 * The domains DNS Lookup offers under its field: the last one looked up and saved queries. No
 * gateway: a router address is not a domain to look up. Every value is validated and flattened
 * here, where it enters state; stored text is not trusted to be a bare host. A saved query's
 * record types are ignored: a chip fills the domain only.
 */
@HiltViewModel
class DnsSuggestionsViewModel internal constructor(
    lastHost: Flow<String?>,
    saved: Flow<List<SavedDnsQuery>>,
) : ViewModel() {
    @Inject
    constructor(
        history: DnsHistoryDao,
        saved: SavedDnsQueryRepository,
    ) : this(
        lastHost = history.getRecent(1).map { it.firstOrNull()?.query },
        saved = saved.queries,
    )

    val sources: StateFlow<HostSuggestionSources> = combine(
        lastHost.catchStorage(null),
        saved.catchStorage(emptyList()),
    ) { last, saved ->
        HostSuggestionSources(
            last = last?.let(::usable),
            saved = saved.mapNotNull { query ->
                val host = usable(query.options.domain) ?: return@mapNotNull null
                NamedHost(DisplayText.flatten(query.name)?.takeIf { it.isNotBlank() } ?: host, host)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HostSuggestionSources())

    // Suggestions are optional, so a damaged store of any kind (an IOException, a Room error, a
    // missing key in a saved query) costs the chips from that source and never the screen.
    // Cancellation still propagates.
    private fun <T> Flow<T>.catchStorage(fallback: T): Flow<T> =
        catch { error -> if (error is CancellationException) throw error else emit(fallback) }

    /**
     * A domain worth offering: a bare host that DNS Lookup itself would accept when Lookup is
     * pressed. The length is bounded BEFORE [HostName.sanitize]: its regex can overflow the stack
     * on a very long input, and no name over 253 characters is valid anyway.
     */
    private fun usable(domain: String): String? {
        if (domain.trim().removeSuffix(".").length > MAX_DOMAIN_LENGTH) return null
        return HostName.sanitize(domain)?.takeIf(::isValidDnsName)
    }

    private companion object {
        const val MAX_DOMAIN_LENGTH = 253
    }
}
