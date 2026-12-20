package com.ventouxlabs.netlens.tile

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.ventouxlabs.netlens.R
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidence
import com.ventouxlabs.netlens.core.network.DefaultNetworkEvidenceReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ConnectionSummary(val subtitle: Int, val validated: Boolean = false)

internal fun connectionSummary(evidence: DefaultNetworkEvidence): ConnectionSummary = when (evidence) {
    DefaultNetworkEvidence.NoDefaultNetwork -> ConnectionSummary(R.string.tile_offline)
    DefaultNetworkEvidence.NetworkChanged -> ConnectionSummary(R.string.tile_changed)
    DefaultNetworkEvidence.Unavailable -> ConnectionSummary(R.string.tile_unavailable)
    is DefaultNetworkEvidence.Reported -> when {
        evidence.captivePortalDetected -> ConnectionSummary(R.string.tile_portal)
        !evidence.internetValidated -> ConnectionSummary(R.string.tile_unconfirmed)
        evidence.usesVpn -> ConnectionSummary(R.string.tile_vpn, true)
        else -> ConnectionSummary(R.string.tile_online, true)
    }
}

/** Passive only, like opening Diagnosis. Never run the separate endpoint test from Quick Settings. */
class ConnectionTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var reading: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        refresh()
    }

    private fun refresh() {
        reading?.cancel()
        reading = scope.launch {
            val evidence = withContext(Dispatchers.IO) { DefaultNetworkEvidenceReader(applicationContext).read() }
            val summary = connectionSummary(evidence)
            val tile = qsTile ?: return@launch
            tile.subtitle = getString(summary.subtitle)
            tile.state = if (summary.validated) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onStopListening() {
        reading?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}

@Composable
internal fun rememberAddConnectionTile(): (() -> Unit)? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    val context = LocalContext.current
    val manager = context.getSystemService(StatusBarManager::class.java) ?: return null
    var added by rememberSaveable { mutableStateOf(false) }
    var requesting by androidx.compose.runtime.remember { mutableStateOf(false) }
    if (added || requesting) return null
    return {
        requesting = true
        manager.requestAddTileService(
            ComponentName(context, ConnectionTileService::class.java),
            context.getString(R.string.tile_connection),
            Icon.createWithResource(context, R.drawable.ic_tile_connection),
            context.mainExecutor,
        ) { result ->
            requesting = false
            added = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
        }
    }
}
