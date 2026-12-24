package com.ventouxlabs.netlens.feature.traceroute.engine

import java.net.InetAddress
import com.ventouxlabs.netlens.core.network.pingProgram
import com.ventouxlabs.netlens.core.network.lookUpAddresses
import com.ventouxlabs.netlens.core.network.isIpv6Target
import com.ventouxlabs.netlens.core.network.IpVersion
import com.ventouxlabs.netlens.core.network.parseIpLiteral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

private const val MAX_HOST_LENGTH = 253
// One trailing dot marks a fully qualified name; a number with one is not a name.
private val HOST_PATTERN = Regex("^(?![0-9.]*\\.\$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.?\$")

/** Whether [TracerImpl] will run for [host]. A caller asks before offering a host that Start would refuse. */
fun isValidTracerouteHost(host: String): Boolean =
    isIpv6Target(host) ||
        // The trailing dot is not part of the name, so it does not count against the limit.
        host.isNotBlank() && host.removeSuffix(".").length <= MAX_HOST_LENGTH &&
        !host.startsWith("-") && HOST_PATTERN.matches(host)

private const val INVALID_TRACEROUTE_HOST =
    "Invalid host: enter a hostname or IP address. IPv6 addresses that start with fe80 are not supported."

class TracerImpl internal constructor(
    // By default a name does not resolve, so a test reaches no DNS server unless it says so.
    private val lookUp: suspend (String) -> List<InetAddress> = { emptyList() },
    private val runPing: (List<String>) -> String,
) : Tracer {

    @Inject
    constructor() : this(::lookUpAddresses, ::runPingProcess)

    private companion object {
        // iputils prints the source as "1.2.3.4" or "name (1.2.3.4)", with a colon after it on
        // Android and without one in newer releases. The time is "time=12.5 ms", "time=12,5 ms" in
        // a comma-decimal locale, or "time<1 ms" for a reply faster than the clock resolves.
        // Group 2 is "=" or "<", group 3 the number.
        val REPLY_REGEX = Regex(
            """^\d+ bytes from (.+?)\s+icmp_seq=\d+.*?time([=<])(\d+(?:[.,]\d+)?)\s*ms""",
            RegexOption.MULTILINE,
        )
        val EXCEEDED_REGEX = Regex(
            """^From (.+?)\s+icmp_seq=\d+\s+(?:Time to live exceeded|Time exceeded: Hop limit)""",
            RegexOption.MULTILINE,
        )
        // A router, or the phone itself, saying the probe can go no further. The last form is IPv6's.
        val UNREACHABLE_REGEX = Regex(
            """^From (.+?)\s+icmp_seq=\d+\s+""" +
                """(?:Destination (?:Net|Host|Port|Protocol) (?:Unreachable|Prohibited|Unknown)|Packet filtered|Destination unreachable:)""",
            RegexOption.MULTILINE,
        )
        // ping's first line once it has an address to probe.
        val HEADER_REGEX = Regex("""^PING """, RegexOption.MULTILINE)
        // The address in that line: "PING name (1.2.3.4) 56(84)", or "PING name(2001:db8::7) 56" for IPv6.
        val TARGET_REGEX = Regex("""^PING [^\s(]+ ?\(([^()\s]+)\)""", RegexOption.MULTILINE)
        // Printed after the header when the probe never left, for example when a firewall refuses it.
        val SEND_FAILED_REGEX = Regex("""^ping6?: sendmsg: """, RegexOption.MULTILINE)

        /** The made-up reply reported in issue #236 took about 3 s. */
        const val REPLY_WAIT_SECONDS = 5
        /** A reply faster than the clock resolves is counted as this, half of the "<1 ms" bound. */
        const val FAST_REPLY_MS = 0.5f
        val PARENTHESISED_SOURCE = Regex("""\(([^()]*)\):?$""")
    }

    private fun validateHost(host: String): String {
        require(isValidTracerouteHost(host)) { INVALID_TRACEROUTE_HOST }
        return host
    }

    override suspend fun lacksAddress(host: String, version: IpVersion): Boolean =
        com.ventouxlabs.netlens.core.network.lacksAddress(host, version, lookUp)

    override fun trace(host: String, maxHops: Int, version: IpVersion): Flow<TracerouteHop> = flow {
        val sanitized = validateHost(host)
        if (maxHops < 1) return@flow
        // Once, so that every probe of a trace takes the same IP version.
        val program = pingProgram(sanitized, version, lookUp)

        for (ttl in 1..maxHops) {
            if (!coroutineContext.isActive) break

            val output = runPing(listOf(program, "-n", "-c", "1", "-t", ttl.toString(), "-W", "2", "--", sanitized))

            // If the first probe cannot be sent, every later one would read as a timeout too. After
            // that a failure is taken as one lost hop, so a brief drop does not cut the path short.
            val neverSent = !HEADER_REGEX.containsMatchIn(output) || SEND_FAILED_REGEX.containsMatchIn(output)
            if (neverSent && ttl == 1) throw PingFailedException(output)

            // Only the destination answers with an echo reply, and nothing lies past an unreachable one.
            val last = parseReply(ttl, output) ?: parseUnreachable(ttl, output)
            emit((last ?: parseExceeded(ttl, output)).copy(probedIp = parseTarget(output)))
            if (last != null) break
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun replies(address: String): Boolean = withContext(Dispatchers.IO) {
        val wait = REPLY_WAIT_SECONDS.toString()
        val command = listOf(programFor(validateHost(address)), "-n", "-c", "1", "-W", wait, "--", address)
        try {
            REPLY_REGEX.containsMatchIn(runPing(command))
        } catch (_: IOException) {
            false
        }
    }

    override suspend fun roundTrip(address: String): Float? = withContext(Dispatchers.IO) {
        if (!isPingable(address)) return@withContext null
        try {
            parseRoundTrip(runPing(listOf(programFor(address), "-n", "-c", "1", "-W", "2", "--", address)))
        } catch (_: IOException) {
            null
        }
    }

    override suspend fun probe(target: String, ttl: Int): TtlAnswer? = withContext(Dispatchers.IO) {
        if (!isPingable(target)) return@withContext null
        val output = try {
            runPing(listOf(programFor(target), "-n", "-c", "1", "-t", ttl.toString(), "-W", "2", "--", target))
        } catch (_: IOException) {
            return@withContext null
        }
        parseReply(ttl, output)?.ip?.let { TtlAnswer(it, arrived = true) }
            ?: parseExceeded(ttl, output).ip?.let { TtlAnswer(it, arrived = false) }
    }

    /** For an address, which needs no lookup. */
    private fun programFor(address: String): String = if (isIpv6Target(address)) "ping6" else "ping"

    private fun parseTarget(output: String): String? =
        TARGET_REGEX.find(output)?.groupValues?.get(1)?.substringBefore('%')?.takeIf { parseIpLiteral(it) != null }

    private fun parseUnreachable(ttl: Int, output: String): TracerouteHop? {
        val match = UNREACHABLE_REGEX.find(output) ?: return null
        val ip = sourceAddress(match.groupValues[1])
        return TracerouteHop(hopNumber = ttl, ip = ip, isTimeout = ip == null, isUnreachable = ip != null)
    }

    /** The time of an echo reply in [output], null when there is none. */
    internal fun parseRoundTrip(output: String): Float? =
        REPLY_REGEX.find(output)?.let(::replyTime)

    private fun replyTime(match: MatchResult): Float? =
        if (match.groupValues[2] == "<") FAST_REPLY_MS else match.groupValues[3].replace(',', '.').toFloatOrNull()

    private fun parseReply(ttl: Int, output: String): TracerouteHop? {
        val match = REPLY_REGEX.find(output) ?: return null
        val ip = sourceAddress(match.groupValues[1]) ?: return null
        val rtt = replyTime(match) ?: 0f
        return TracerouteHop(hopNumber = ttl, ip = ip, rttMs = listOf(rtt))
    }

    // ICMP TTL-exceeded replies don't include time= so intermediate hops have no RTT data
    private fun parseExceeded(ttl: Int, output: String): TracerouteHop {
        val ip = EXCEEDED_REGEX.find(output)?.let { sourceAddress(it.groupValues[1]) }
        return TracerouteHop(hopNumber = ttl, ip = ip, isTimeout = ip == null)
    }

    /** The literal address in ping's source field, never the name a router's reverse DNS gave. */
    private fun sourceAddress(source: String): String? {
        val text = PARENTHESISED_SOURCE.find(source)?.groupValues?.get(1) ?: source
        // The whole text is tried first: an IPv6 address can itself end in a colon.
        return listOf(text, text.removeSuffix(":"))
            .map { it.substringBefore('%') }
            .firstOrNull { parseIpLiteral(it) != null }
    }
}

private fun runPingProcess(command: List<String>): String {
    val process = ProcessBuilder(command)
        .redirectErrorStream(true)
        .start()
    return try {
        process.inputStream.bufferedReader().readText().also { process.waitFor() }
    } finally {
        process.destroyForcibly()
    }
}
