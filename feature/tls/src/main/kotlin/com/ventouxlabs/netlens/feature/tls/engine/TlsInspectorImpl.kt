package com.ventouxlabs.netlens.feature.tls.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.core.network.isIpv6Target
import com.ventouxlabs.netlens.core.network.parseIpLiteral
import com.ventouxlabs.netlens.feature.tls.model.TlsCertInfo
import com.ventouxlabs.netlens.feature.tls.model.TlsInspectResult
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.cert.X509Certificate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class TlsInspectorImpl internal constructor(
    // The platform's HTTPS name matching. A raw SSLSocket checks the chain but never the name.
    private val verifier: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier(),
    private val resolve: (String) -> InetAddress,
) : TlsInspector {

    @Inject
    constructor() : this(resolve = InetAddress::getByName)

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        private val DATE_PATTERN = "yyyy-MM-dd HH:mm:ss z"

        fun dateFormat(): DateTimeFormatter = DateTimeFormatter
            .ofPattern(DATE_PATTERN, Locale.US)
            .withZone(ZoneId.systemDefault())
    }

    override suspend fun inspect(host: String, port: Int): TlsInspectResult =
        withContext(Dispatchers.IO) {
            validateHost(host)
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            var socket: SSLSocket? = null
            try {
                socket = factory.createSocket() as SSLSocket
                socket.soTimeout = CONNECT_TIMEOUT_MS
                socket.connect(socketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket.startHandshake()

                val session = socket.session
                val protocol = session.protocol
                val cipherSuite = session.cipherSuite
                val peerCerts = session.peerCertificates

                val certificates = peerCerts
                    .filterIsInstance<X509Certificate>()
                    .map { cert -> mapCertificate(cert) }

                TlsInspectResult(
                    host = host,
                    port = port,
                    protocol = protocol,
                    cipherSuite = cipherSuite,
                    certificates = certificates,
                    namesHost = namesHost(host, session),
                )
            } finally {
                socket?.close()
            }
        }

    /**
     * Whether the server's certificate is for [host]. A mismatch is reported, not thrown, so that
     * the chain can still be inspected.
     *
     * Older Android verifiers compare an address with the certificate's as text, so an address is
     * put in the platform's own spelling first: "2001:DB8:0::1" and "2001:db8::1" are the same.
     */
    internal fun namesHost(host: String, session: SSLSession): Boolean =
        verifier.verify(parseIpLiteral(host)?.hostAddress ?: host.removeSuffix("."), session)

    /**
     * The TLS layer takes the server name from the address it connects to, and a name sent to the
     * server carries no trailing dot (RFC 6066). So a dotted name is looked up as written, which
     * keeps the resolver from appending a search domain, and handed to the socket without the dot.
     * The JDK trims such a dot itself; Conscrypt, the provider on Android, sends no server name.
     */
    internal fun socketAddress(host: String, port: Int): InetSocketAddress {
        val serverName = host.removeSuffix(".")
        if (serverName == host) return InetSocketAddress(host, port)
        return InetSocketAddress(renamed(resolve(host), serverName), port)
    }

    /** A link-local IPv6 address cannot be connected to without its zone, so the zone is kept. */
    private fun renamed(address: InetAddress, name: String): InetAddress =
        if (address is Inet6Address && address.scopeId != 0) {
            Inet6Address.getByAddress(name, address.address, address.scopeId)
        } else {
            InetAddress.getByAddress(name, address.address)
        }

    private fun validateHost(host: String) {
        require(isValidTlsHost(host)) { INVALID_TLS_HOST }
    }

    private fun mapCertificate(cert: X509Certificate): TlsCertInfo {
        val now = Date()
        val isExpired = now.after(cert.notAfter)
        val diffMs = cert.notAfter.time - now.time
        val daysUntilExpiry = if (isExpired) {
            -TimeUnit.MILLISECONDS.toDays(-diffMs)
        } else {
            TimeUnit.MILLISECONDS.toDays(diffMs)
        }
        val formatter = dateFormat()

        return TlsCertInfo(
            subjectCN = extractCN(cert.subjectX500Principal.name),
            issuerCN = extractCN(cert.issuerX500Principal.name),
            serialNumber = cert.serialNumber.toString(16),
            notBefore = formatter.format(cert.notBefore.toInstant()),
            notAfter = formatter.format(cert.notAfter.toInstant()),
            signatureAlgorithm = cert.sigAlgName,
            isExpired = isExpired,
            daysUntilExpiry = daysUntilExpiry,
        )
    }

    private fun extractCN(dn: String): String {
        return dn.split(",")
            .map { it.trim() }
            .firstOrNull { it.startsWith("CN=", ignoreCase = true) }
            ?.substringAfter("=")
            ?: dn
    }
}

private const val MAX_HOST_LENGTH = 253
private const val INVALID_TLS_HOST =
    "Invalid host: enter a hostname or IP address. IPv6 addresses that start with fe80 are not supported."

// One trailing dot marks a fully qualified name; a number with one is not a name.
private val HOST_PATTERN = Regex(
    "^(?![0-9.]*\\.$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*" +
        "[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.?$",
)

/** Whether [TlsInspectorImpl] will inspect [host]. Chips offer only hosts that pass. */
fun isValidTlsHost(host: String): Boolean =
    isIpv6Target(host) ||
        host.isNotBlank() &&
        // The dot is not part of the name, so it does not count against the limit.
        host.removeSuffix(".").length <= MAX_HOST_LENGTH &&
        !host.startsWith("-") &&
        HOST_PATTERN.matches(host)
