package com.ventouxlabs.netlens.feature.ping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ventouxlabs.netlens.core.data.dao.PingHistoryDao
import com.ventouxlabs.netlens.core.data.preferences.SavedPingTarget
import com.ventouxlabs.netlens.core.data.preferences.SavedPingTargetRepository
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.NetworkInterfaceInfo
import com.ventouxlabs.netlens.core.network.NetworkInterfaceProvider
import com.ventouxlabs.netlens.core.ui.HostSuggestionSources
import com.ventouxlabs.netlens.core.ui.NamedHost
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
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
 * The hosts Ping offers under its host field. Every value is validated and flattened here, where
 * it enters state: a History or saved-target host is text the app stored, a gateway is what the
 * network reported, and none of it is trusted to be a bare host.
 */
@HiltViewModel
class PingSuggestionsViewModel internal constructor(
    private val readGateway: () -> String?,
    lastHost: Flow<String?>,
    saved: Flow<List<SavedPingTarget>>,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    @Inject
    constructor(
        interfaces: NetworkInterfaceProvider,
        history: PingHistoryDao,
        saved: SavedPingTargetRepository,
    ) : this(
        readGateway = { usableGateway(interfaces.getActiveNetworkInterface()) },
        lastHost = history.getRecent(1).map { it.firstOrNull()?.host },
        saved = saved.targets,
        io = Dispatchers.IO,
    )

    private val gateway = MutableStateFlow<String?>(null)

    val sources: StateFlow<HostSuggestionSources> = combine(
        gateway,
        lastHost.catchStorage(null),
        saved.catchStorage(emptyList()),
    ) { gateway, last, saved ->
        HostSuggestionSources(
            gateway = gateway?.let(HostName::sanitize),
            last = last?.let(HostName::sanitize),
            saved = saved.mapNotNull { target ->
                val host = HostName.sanitize(target.options.host) ?: return@mapNotNull null
                NamedHost(DisplayText.flatten(target.name)?.takeIf { it.isNotBlank() } ?: host, host)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HostSuggestionSources())

    /** The network can change while the screen is open, so the gateway is read again on request. */
    fun refreshGateway() {
        viewModelScope.launch { gateway.value = withContext(io) { readGateway() } }
    }

    private fun <T> Flow<T>.catchStorage(fallback: T): Flow<T> =
        catch { error -> if (error is IOException) emit(fallback) else throw error }
}

/** A VPN's route is not the router in the room, so it is not offered as "the gateway". */
internal fun usableGateway(active: NetworkInterfaceInfo?): String? = active?.takeUnless { it.isVpn }?.gateway
