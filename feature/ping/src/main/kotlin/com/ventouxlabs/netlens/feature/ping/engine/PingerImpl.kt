package com.ventouxlabs.netlens.feature.ping.engine

import com.ventouxlabs.netlens.core.network.pingProgram
import com.ventouxlabs.netlens.core.network.IpVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ventouxlabs.netlens.core.network.isIpv6Target
import com.ventouxlabs.netlens.feature.ping.model.PingResult
import java.io.IOException
import javax.inject.Inject

private const val MAX_HOST_LENGTH = 253
// One trailing dot marks a fully qualified name; a number with one is not a name.
private val HOST_PATTERN = Regex("^(?![0-9.]*\\.\$)(?:[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)*[a-zA-Z0-9](?:[a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.?\$")

internal const val INVALID_PING_HOST = "Invalid host: enter a hostname or IP address. IPv6 addresses that start with fe80 are not supported."

/** Whether [PingerImpl] will run for [host]. A caller asks before starting anything alongside the run. */
fun isValidPingHost(host: String): Boolean =
    isIpv6Target(host) ||
        // The trailing dot is not part of the name, so it does not count against the limit.
        host.isNotBlank() && host.removeSuffix(".").length <= MAX_HOST_LENGTH &&
        !host.startsWith("-") && HOST_PATTERN.matches(host)

class PingerImpl @Inject constructor() : Pinger {

    override fun ping(host: String, count: Int, version: IpVersion): Flow<PingResult> =
        runPingProcess(host, version, listOf("-c", count.toString(), "--", host))

    // The 1s send interval (explicit -i 1 here, the default for the fixed run above) is
    // mirrored by PingViewModel.WATCHDOG_INTERVAL_MS — change one and the watchdog paints
    // phantom timeouts. No test can link a process argument to a ViewModel constant.
    override fun pingContinuous(host: String, version: IpVersion): Flow<PingResult> =
        runPingProcess(host, version, listOf("-i", "1", "--", host))

    override suspend fun lacksAddress(host: String, version: IpVersion): Boolean =
        com.ventouxlabs.netlens.core.network.lacksAddress(host, version)

    private fun runPingProcess(
        host: String,
        version: IpVersion,
        args: List<String>,
    ): Flow<PingResult> = callbackFlow {
        // Inside the flow, so that a refused host reaches the collector's `catch`. Thrown from the
        // call that builds the flow, it passed every caller's handling and crashed the app.
        require(isValidPingHost(host)) { INVALID_PING_HOST }
        val command = listOf(pingProgram(host, version)) + args
        val process = withContext(Dispatchers.IO) {
            ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()
        }

        launch(Dispatchers.IO) {
            try {
                process.inputStream.bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val result = PingOutputParser.parseReplyLine(line)
                        if (result != null) {
                            send(result)
                        }
                    }
                }
                channel.close()
            } catch (_: IOException) {
                channel.close()
            }
        }

        awaitClose {
            process.destroy()
        }
    }
}
