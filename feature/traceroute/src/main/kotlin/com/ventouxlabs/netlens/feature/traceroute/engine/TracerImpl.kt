package com.ventouxlabs.netlens.feature.traceroute.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import com.ventouxlabs.netlens.feature.traceroute.model.TracerouteHop
import javax.inject.Inject
import kotlin.coroutines.coroutineContext

class TracerImpl internal constructor(private val runPing: (List<String>) -> String) : Tracer {

    @Inject
    constructor() : this(::runPingProcess)

    private companion object {
        // One trailing dot marks a fully qualified name; a number with one is not a name.
        val HOST_PATTERN = Regex("^(?![0-9.]*\\.\$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.?\$")
        // iputils prints the source as "1.2.3.4" or "name (1.2.3.4)", with a colon after it on
        // Android and without one in newer releases.
        val REPLY_REGEX = Regex(
            """^\d+ bytes from (.+?)\s+icmp_seq=\d+.*?time=(\d+(?:\.\d+)?)\s*ms""",
            RegexOption.MULTILINE,
        )
        val EXCEEDED_REGEX = Regex(
            """^From (.+?)\s+icmp_seq=\d+\s+(?:Time to live exceeded|Time exceeded: Hop limit)""",
            RegexOption.MULTILINE,
        )
        val PARENTHESISED_SOURCE = Regex("""\(([^()]*)\):?$""")
    }

    private fun validateHost(host: String): String {
        // The trailing dot is not part of the name, so it does not count against the limit.
        require(
            host.isNotBlank() && host.removeSuffix(".").length <= 253 &&
                !host.startsWith("-") && HOST_PATTERN.matches(host),
        ) {
            "Invalid host"
        }
        return host
    }

    override fun trace(host: String, maxHops: Int): Flow<TracerouteHop> = flow {
        val sanitized = validateHost(host)

        for (ttl in 1..maxHops) {
            if (!coroutineContext.isActive) break

            val output = runPing(listOf("ping", "-n", "-c", "1", "-t", ttl.toString(), "-W", "2", "--", sanitized))

            val reply = parseReply(ttl, output)
            emit(reply ?: parseExceeded(ttl, output))

            // Only the destination answers with an echo reply.
            if (reply != null) break
        }
    }.flowOn(Dispatchers.IO)

    private fun parseReply(ttl: Int, output: String): TracerouteHop? {
        val match = REPLY_REGEX.find(output) ?: return null
        val ip = sourceAddress(match.groupValues[1]) ?: return null
        val rtt = match.groupValues[2].toFloatOrNull() ?: 0f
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
