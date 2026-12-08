package com.ventouxlabs.netlens.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.Network
import android.os.CancellationSignal
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import javax.inject.Inject
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

enum class EndpointDns { RESOLVED, UNRESOLVED, TIMED_OUT }
enum class EndpointTls { CONNECTED, FAILED, SKIPPED_DNS, SKIPPED_ADDRESS, SKIPPED_PROXY }

sealed interface DefaultNetworkProbeResult {
    data object NoDefaultNetwork : DefaultNetworkProbeResult
    data object NetworkChanged : DefaultNetworkProbeResult
    data object Unavailable : DefaultNetworkProbeResult
    data class Checked(val dns: EndpointDns, val tls: EndpointTls) : DefaultNetworkProbeResult
}

class DefaultNetworkProbe @Inject constructor(@ApplicationContext private val context: Context) {
    suspend fun run(): DefaultNetworkProbeResult {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return DefaultNetworkProbeResult.Unavailable
        return checkEndpoint(
            activeNetwork = { manager.activeNetwork },
            resolve = { network -> withTimeoutOrNull(TIMEOUT_MS.toLong()) { resolveEndpoint(network) } },
            hasProxy = { network -> manager.defaultProxy != null || manager.getLinkProperties(network)?.httpProxy != null },
            connect = ::connectTls,
        )
    }

    private suspend fun resolveEndpoint(network: Network): List<InetAddress> = suspendCancellableCoroutine { continuation ->
        val cancellation = CancellationSignal()
        continuation.invokeOnCancellation { cancellation.cancel() }
        DnsResolver.getInstance().query(
            network, HOST, DnsResolver.FLAG_NO_CACHE_LOOKUP, Runnable::run, cancellation,
            object : DnsResolver.Callback<List<InetAddress>> {
                override fun onAnswer(answer: List<InetAddress>, rcode: Int) {
                    continuation.resume(if (rcode == 0) answer else emptyList())
                }

                override fun onError(error: DnsResolver.DnsException) {
                    continuation.resume(emptyList())
                }
            },
        )
    }

    private fun connectTls(network: Network, address: InetAddress) {
        network.socketFactory.createSocket().use { socket ->
            socket.connect(InetSocketAddress(address, PORT), TIMEOUT_MS)
            socket.soTimeout = TIMEOUT_MS
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            (factory.createSocket(socket, HOST, PORT, true) as SSLSocket).use { tls ->
                tls.sslParameters = tls.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                tls.startHandshake()
            }
        }
    }

    companion object {
        const val HOST = "www.google.com"
        const val PORT = 443
        private const val TIMEOUT_MS = 5_000
    }
}

internal suspend fun <NetworkKey : Any> checkEndpoint(
    activeNetwork: () -> NetworkKey?,
    resolve: suspend (NetworkKey) -> List<InetAddress>?,
    hasProxy: (NetworkKey) -> Boolean,
    connect: (NetworkKey, InetAddress) -> Unit,
): DefaultNetworkProbeResult {
    try {
        val network = activeNetwork() ?: return DefaultNetworkProbeResult.NoDefaultNetwork
        val addresses = resolve(network)
        if (activeNetwork() != network) return DefaultNetworkProbeResult.NetworkChanged
        val dns = when {
            addresses == null -> EndpointDns.TIMED_OUT
            addresses.isEmpty() -> EndpointDns.UNRESOLVED
            else -> EndpointDns.RESOLVED
        }
        val tls = when {
            addresses.isNullOrEmpty() -> EndpointTls.SKIPPED_DNS
            addresses.any(::isUnsuitableEndpointAddress) -> EndpointTls.SKIPPED_ADDRESS
            hasProxy(network) -> EndpointTls.SKIPPED_PROXY
            else -> try {
                connect(network, addresses.first())
                EndpointTls.CONNECTED
            } catch (_: IOException) {
                EndpointTls.FAILED
            }
        }
        return if (activeNetwork() == network) DefaultNetworkProbeResult.Checked(dns, tls)
        else DefaultNetworkProbeResult.NetworkChanged
    } catch (_: SecurityException) {
        return DefaultNetworkProbeResult.Unavailable
    }
}

private fun isUnsuitableEndpointAddress(address: InetAddress): Boolean {
    val bytes = address.address
    val sharedIpv4 = bytes.size == 4 && bytes[0].toInt() == 100 && (bytes[1].toInt() and 0xc0) == 64
    return sharedIpv4 || address.isAnyLocalAddress || address.isMulticastAddress || SsrfGuard.isBlockedAddress(address)
}
