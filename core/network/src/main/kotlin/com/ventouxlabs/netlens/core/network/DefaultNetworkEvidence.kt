package com.ventouxlabs.netlens.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

enum class EvidenceTransport { WIFI, CELLULAR, ETHERNET, BLUETOOTH }

sealed interface DefaultNetworkEvidence {
    data object NoDefaultNetwork : DefaultNetworkEvidence
    data object NetworkChanged : DefaultNetworkEvidence
    data object Unavailable : DefaultNetworkEvidence

    data class Reported(
        val transports: Set<EvidenceTransport>,
        val usesVpn: Boolean,
        val internetValidated: Boolean,
        val captivePortalDetected: Boolean,
    ) : DefaultNetworkEvidence
}

class DefaultNetworkEvidenceReader @Inject constructor(@ApplicationContext private val context: Context) {
    fun read(): DefaultNetworkEvidence {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return DefaultNetworkEvidence.Unavailable
        return readStableDefaultNetwork(
            activeNetwork = { manager.activeNetwork },
            readCapabilities = { network -> manager.getNetworkCapabilities(network)?.toEvidence() },
        )
    }
}

internal fun <NetworkKey : Any> readStableDefaultNetwork(
    activeNetwork: () -> NetworkKey?,
    readCapabilities: (NetworkKey) -> DefaultNetworkEvidence.Reported?,
): DefaultNetworkEvidence = try {
    val before = activeNetwork()
    val evidence = before?.let(readCapabilities)
    when {
        activeNetwork() != before -> DefaultNetworkEvidence.NetworkChanged
        before == null -> DefaultNetworkEvidence.NoDefaultNetwork
        else -> evidence ?: DefaultNetworkEvidence.Unavailable
    }
} catch (_: SecurityException) {
    DefaultNetworkEvidence.Unavailable
}

private fun NetworkCapabilities.toEvidence() = DefaultNetworkEvidence.Reported(
    transports = buildSet {
        if (hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add(EvidenceTransport.WIFI)
        if (hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add(EvidenceTransport.CELLULAR)
        if (hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add(EvidenceTransport.ETHERNET)
        if (hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) add(EvidenceTransport.BLUETOOTH)
    },
    usesVpn = hasTransport(NetworkCapabilities.TRANSPORT_VPN),
    internetValidated = hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    captivePortalDetected = hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL),
)
