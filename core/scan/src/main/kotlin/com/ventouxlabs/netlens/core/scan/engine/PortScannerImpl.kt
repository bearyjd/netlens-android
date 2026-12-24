package com.ventouxlabs.netlens.core.scan.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import com.ventouxlabs.netlens.core.network.isIpv6Target
import com.ventouxlabs.netlens.core.scan.model.PortResult
import com.ventouxlabs.netlens.core.scan.model.PortRiskClassifier
import com.ventouxlabs.netlens.core.scan.model.WellKnownPorts
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject

// One trailing dot marks a fully qualified name; a number with one is not a name.
private val HOST_PATTERN = Regex("^(?![0-9.]*\\.\$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.?\$")

/** Whether [PortScannerImpl] will scan [host]. */
fun isValidScanHost(host: String): Boolean =
    isIpv6Target(host) || host.isNotBlank() && !host.startsWith("-") && HOST_PATTERN.matches(host)

private const val INVALID_SCAN_HOST =
    "Invalid host: enter a hostname or IP address. IPv6 addresses that start with fe80 are not supported."

class PortScannerImpl @Inject constructor() : PortScanner {

    override fun scan(
        host: String,
        ports: List<Int>,
        timeoutMs: Int,
    ): Flow<PortResult> = channelFlow {
        require(ports.size <= MAX_SCAN_PORTS) { "Too many ports: ${ports.size} exceeds limit of $MAX_SCAN_PORTS" }
        require(ports.all { it in 1..MAX_PORT }) { "All ports must be in range 1-65535" }
        require(isValidScanHost(host)) { INVALID_SCAN_HOST }
        val batches = ports.chunked(BATCH_SIZE)
        for (batch in batches) {
            coroutineScope {
                val jobs = batch.map { port ->
                    async {
                        scanPort(host, port, timeoutMs)
                    }
                }
                for (job in jobs) {
                    send(job.await())
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun scanPort(host: String, port: Int, timeoutMs: Int): PortResult {
        val serviceName = WellKnownPorts.getServiceName(port)
        val startTime = System.nanoTime()
        var socket: Socket? = null
        return try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            val latencyMs = (System.nanoTime() - startTime) / NS_PER_MS
            PortResult(
                port = port,
                serviceName = serviceName,
                isOpen = true,
                latencyMs = latencyMs,
                riskLevel = PortRiskClassifier.classifyRisk(port, true),
                description = WellKnownPorts.getDescription(port),
            )
        } catch (_: IOException) {
            PortResult(
                port = port,
                serviceName = serviceName,
                isOpen = false,
                latencyMs = 0,
                riskLevel = PortRiskClassifier.classifyRisk(port, false),
                description = WellKnownPorts.getDescription(port),
            )
        } finally {
            try {
                socket?.close()
            } catch (_: IOException) {
                // Ignore close errors
            }
        }
    }

    private companion object {
        const val BATCH_SIZE = 50
        const val MAX_SCAN_PORTS = 10_000
        const val MAX_PORT = 65535
        const val NS_PER_MS = 1_000_000L
    }
}
