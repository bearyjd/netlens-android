package com.ventouxlabs.netlens.feature.traceroute

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.TracerouteHistoryDao
import com.ventouxlabs.netlens.core.data.preferences.SavedTracerouteTarget
import com.ventouxlabs.netlens.core.data.preferences.SavedTracerouteTargetRepository
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import com.ventouxlabs.netlens.feature.traceroute.engine.isValidTracerouteHost
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The hosts Traceroute offers under its host field. Every value is validated and flattened here, where
 * it enters state: a History or saved-target host is text the app stored, a gateway is what the
 * network reported, and none of it is trusted to be a bare host.
 */
@HiltViewModel
class TracerouteSuggestionsViewModel internal constructor(
    private val readGateway: () -> String?,
    lastHost: Flow<String?>,
    saved: Flow<List<SavedTracerouteTarget>>,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(
        interfaces: NetworkInterfaceProvider,
        history: TracerouteHistoryDao,
        saved: SavedTracerouteTargetRepository,
    ) : this(
        readGateway = { usableGateway(interfaces.getActiveNetworkInterface()) },
        lastHost = history.getRecent(1).map { it.firstOrNull()?.host },
        saved = saved.targets,
        io = Dispatchers.IO,
    )

    private val gateway = MutableStateFlow<String?>(null)
    private var refreshJob: Job? = null

    val sources: StateFlow<HostSuggestionSources> = combine(
        gateway,
        lastHost.catchStorage(null),
        saved.catchStorage(emptyList()),
    ) { gateway, last, saved ->
        HostSuggestionSources(
            gateway = gateway?.let(::usable),
            last = last?.let(::usable),
            saved = saved.mapNotNull { target ->
                val host = usable(target.host) ?: return@mapNotNull null
                NamedHost(DisplayText.flatten(target.name)?.takeIf { it.isNotBlank() } ?: host, host)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HostSuggestionSources())

    /** The network can change while the screen is open, so the gateway is read again on request. */
    fun refreshGateway() {
        // Two reads can finish out of order; only the latest request may write.
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch { gateway.value = withContext(io) { readGateway() } }
    }

    // Suggestions are optional, so a damaged store (an IOException, a Room error, a missing key in
    // a saved target) costs the chips from that source and never the screen. Cancellation still
    // propagates.
    private fun <T> Flow<T>.catchStorage(fallback: T): Flow<T> =
        catch { error -> if (error is CancellationException) throw error else emit(fallback) }

    /** A host worth offering: a bare host that Traceroute itself would accept when Start is pressed. */
    private fun usable(host: String): String? =
        // Bounded first: sanitize runs regexes that can overflow the stack on a huge stored value.
        host.takeIf { it.length <= MAX_SUGGESTED_HOST_LENGTH }
            ?.let(HostName::sanitize)
            ?.takeIf(::isValidTracerouteHost)
}

private const val MAX_SUGGESTED_HOST_LENGTH = 253

/**
 * "The gateway" means the router of the Wi-Fi or Ethernet network the phone is on. A VPN's route and
 * a mobile network's next hop are not that router, and an unspecified address would trace the phone.
 */
internal fun usableGateway(active: NetworkInterfaceInfo?): String? =
    active?.takeIf { it.isLan && !it.isVpn }?.gateway?.takeUnless { it == "0.0.0.0" || it == "::" }
