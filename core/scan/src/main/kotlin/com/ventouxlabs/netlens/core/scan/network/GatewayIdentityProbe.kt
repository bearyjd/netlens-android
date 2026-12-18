package com.ventouxlabs.netlens.core.scan.network

import android.annotation.SuppressLint
import com.ventouxlabs.netlens.core.scan.model.identity.DeviceIdentifier
import com.ventouxlabs.netlens.core.scan.model.identity.IdentifierKind
import com.ventouxlabs.netlens.core.scan.model.identity.ObservationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.SocketFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * Where the gateway of the LAN is, and how to reach it without leaving that LAN. [networkId] tells two
 * networks apart (the platform network handle), so nothing learned on one is served on another.
 */
class GatewayEndpoint(val address: InetAddress, val networkId: Long, val socketFactory: SocketFactory)

/** The platform boundary of [GatewayIdentityProbeImpl]: the Wi-Fi or Ethernet (non-VPN) network's gateway, if any. */
interface GatewayLocator {
    fun locate(): GatewayEndpoint?
}

/**
 * Names a network by what its gateway proves, for a phone that cannot read the ARP table and so has
 * no gateway MAC. Never part of a foreground scan's own reads: a caller asks for it explicitly.
 */
interface GatewayIdentityProbe {
    /** A `gw-id` key proven by a completed TLS handshake with the LAN gateway, or null when it cannot be had. */
    suspend fun probe(): NetworkKey?
}

/**
 * One TLS handshake with the gateway on port 443 and nothing else: no HTTP request, no redirect, no
 * server name, and nothing from the router is read except its certificate, which becomes a hash. The
 * socket comes from the LAN network itself, so a VPN or cellular path is never used, and only a
 * private IPv4 target is allowed, so a stale or tunnelled gateway address cannot make this reach a
 * public host.
 *
 * The key is accepted only for a self-signed certificate whose signature verifies under its own
 * public key (an issuer equal to the subject is not enough), and the handshake having completed shows
 * the router holds the matching private key, so a replayed copy of someone's certificate is no use.
 * Certificates signed by a CA are refused: they say nothing about this router that its name did not.
 */
@Singleton
class GatewayIdentityProbeImpl internal constructor(
    private val locator: GatewayLocator,
    private val clock: () -> Long,
    private val port: Int,
    private val allowTarget: (InetAddress) -> Boolean,
) : GatewayIdentityProbe {

    @Inject
    constructor(locator: GatewayLocator) : this(locator, System::currentTimeMillis, TLS_PORT, ::isProbeTarget)

    private class Cached(val key: NetworkKey?, val at: Long)

    private val cache = ConcurrentHashMap<String, Cached>()

    override suspend fun probe(): NetworkKey? {
        val endpoint = locator.locate() ?: return null
        if (!allowTarget(endpoint.address)) return null
        // Keyed on the network too: a positive from home must not be served at a hotel with the same gateway address.
        val cacheKey = "${endpoint.networkId}|${endpoint.address.hostAddress}"
        val now = clock()
        cache[cacheKey]?.let { cached ->
            val ttl = if (cached.key != null) POSITIVE_TTL_MS else NEGATIVE_TTL_MS
            if (now - cached.at in 0 until ttl) return cached.key
        }
        val key = withContext(Dispatchers.IO) { handshake(endpoint) }
        cache[cacheKey] = Cached(key, clock())
        return key
    }

    private fun handshake(endpoint: GatewayEndpoint): NetworkKey? {
        val captured = arrayOfNulls<X509Certificate>(1)
        return try {
            val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(CollectOnlyTrustManager(captured)), null) }
            endpoint.socketFactory.createSocket().use { plain ->
                plain.soTimeout = IO_TIMEOUT_MS
                plain.connect(InetSocketAddress(endpoint.address, port), IO_TIMEOUT_MS)
                // The address as text: a platform socket sends no server name for an IP literal.
                context.socketFactory.createSocket(plain, endpoint.address.hostAddress, port, true).use { tls ->
                    (tls as javax.net.ssl.SSLSocket).startHandshake()
                }
            }
            captured[0]?.let(::keyOf)
        } catch (_: Exception) {
            null
        }
    }

    private fun keyOf(leaf: X509Certificate): NetworkKey? {
        if (leaf.subjectX500Principal != leaf.issuerX500Principal) return null
        // A real self-signature: an issuer name equal to the subject is only a claim.
        try {
            leaf.verify(leaf.publicKey)
        } catch (_: Exception) {
            return null
        }
        val digest = MessageDigest.getInstance("SHA-256").run {
            update(DOMAIN)
            update(leaf.publicKey.encoded)
            update(0)
            update(leaf.serialNumber.toByteArray())
            update(0)
            update(leaf.notBefore.time.toString().toByteArray(Charsets.US_ASCII))
            digest()
        }
        val hex = digest.joinToString("") { "%02x".format(it) }
        return NetworkKeys.gatewayIdFrom(DeviceIdentifier(IdentifierKind.TLS_KEY_SHA256, hex, ObservationSource.TLS, proven = true))
    }

    /**
     * Remembers the certificate and trusts nothing: confined to this class, and the certificate it
     * returns is checked by [keyOf] instead. It must never be handed to a connection that sends data.
     */
    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private class CollectOnlyTrustManager(private val into: Array<X509Certificate?>) : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            into[0] = chain.firstOrNull()
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    companion object {
        const val TLS_PORT = 443
        private const val IO_TIMEOUT_MS = 1500
        private const val POSITIVE_TTL_MS = 10 * 60 * 1000L
        private const val NEGATIVE_TTL_MS = 60 * 1000L

        /** Keeps a hash made here apart from any plain SubjectPublicKeyInfo hash; the version is part of the key's meaning. */
        private val DOMAIN = "netlens-gateway-tls-v1\u0000".toByteArray(Charsets.US_ASCII)
    }
}

/**
 * RFC 1918 IPv4 only. [Inet4Address.isSiteLocalAddress] is exactly 10/8, 172.16/12 and 192.168/16, so
 * loopback, 0.0.0.0, link-local, carrier-grade NAT and every public or IPv6 address are refused.
 */
internal fun isProbeTarget(address: InetAddress): Boolean = address is Inet4Address && address.isSiteLocalAddress
