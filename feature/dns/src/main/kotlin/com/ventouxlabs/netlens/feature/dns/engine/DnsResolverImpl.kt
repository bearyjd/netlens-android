package com.ventouxlabs.netlens.feature.dns.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.xbill.DNS.DClass
import org.xbill.DNS.Message
import org.xbill.DNS.Name
import org.xbill.DNS.Record
import org.xbill.DNS.SimpleResolver
import com.ventouxlabs.netlens.core.data.preferences.UserPreferencesRepository
import com.ventouxlabs.netlens.core.data.preferences.isDohUrl
import com.ventouxlabs.netlens.core.data.preferences.isDoqUrl
import com.ventouxlabs.netlens.core.data.preferences.isDotUrl
import com.ventouxlabs.netlens.feature.dns.model.DnsRecordType
import com.ventouxlabs.netlens.feature.dns.model.DnsTypeResult
import java.io.IOException
import java.net.URI
import javax.inject.Inject

/** The absolute name a lookup of [domain] queries; throws if dnsjava refuses it (label or name too long, bad escape). */
internal fun parseDnsName(domain: String): Name = Name.fromString(if (domain.endsWith(".")) domain else "$domain.")

/** True when a lookup of [domain] would get past name parsing, the check [DnsResolverImpl.lookup] applies first. */
fun isValidDnsName(domain: String): Boolean =
    domain.isNotBlank() && runCatching { parseDnsName(domain) }.isSuccess

class DnsResolverImpl internal constructor(
    private val send: (server: String, query: Message) -> Message = ::sendToServer,
    dohClient: () -> DohClient = { DohClient() },
    dotClient: () -> DotClient = { DotClient() },
    doqClient: () -> DoqClient = { DoqClient() },
    private val resolverOverride: suspend () -> String,
) : DnsResolver {

    // Made on first use: most users never choose an encrypted server.
    private val doh by lazy(dohClient)
    private val dot by lazy(dotClient)
    private val doq by lazy(doqClient)

    @Inject
    constructor(preferences: UserPreferencesRepository) :
        this(resolverOverride = { preferences.dnsResolverOverride.first() })

    override suspend fun lookup(
        domain: String,
        types: Set<DnsRecordType>,
    ): Result<List<DnsTypeResult>> = try {
        require(domain.isNotBlank()) { "Domain must not be blank" }
        val results = withContext(Dispatchers.IO) {
            val server = serverFor(resolverOverride())
            // Parsed once, outside the per-type handling: a bad name fails the whole lookup.
            val name = parseDnsName(domain)
            types.map { type ->
                async { resolveType(name, type, server) }
            }.awaitAll()
        }
        Result.success(results)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun resolveType(name: Name, type: DnsRecordType, server: String): DnsTypeResult {
        val query = Message.newQuery(Record.newRecord(name, type.dnsType, DClass.IN))
        val shownServer = displayName(server)
        val start = System.nanoTime()
        fun elapsedMs() = (System.nanoTime() - start) / NANOS_PER_MS
        return try {
            // A failed encrypted query is reported as failed, never retried over plain DNS.
            val response = when {
                isDohUrl(server) -> doh.send(server, query)
                isDotUrl(server) -> dot.send(server, query)
                isDoqUrl(server) -> doq.send(server, query)
                else -> send(server, query)
            }
            DnsResponseMapper.map(type, shownServer, elapsedMs(), response)
        } catch (e: IOException) {
            DnsResponseMapper.transportError(type, shownServer, elapsedMs(), e)
        }
    }

    companion object {
        internal fun serverFor(override: String): String = override.ifBlank { DEFAULT_DNS_SERVER }

        /**
         * What to show for [server]. An encrypted server's address is cut to scheme, host and port: an
         * HTTPS path can hold a private account ID, and results are shared.
         */
        private fun displayName(server: String): String {
            if (!isDohUrl(server) && !isDotUrl(server) && !isDoqUrl(server)) return server
            val uri = URI(server)
            return "${uri.scheme.lowercase()}://${uri.host}" + if (uri.port == -1) "" else ":${uri.port}"
        }

        private fun sendToServer(server: String, query: Message): Message = SimpleResolver(server).apply {
            setTimeout(java.time.Duration.ofSeconds(TIMEOUT_SECONDS))
        }.send(query)

        private const val DEFAULT_DNS_SERVER = "8.8.8.8"
        private const val TIMEOUT_SECONDS = 10L
        private const val NANOS_PER_MS = 1_000_000L
    }
}
