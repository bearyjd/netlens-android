package com.ventouxlabs.netlens.navigation

import com.ventouxlabs.netlens.core.network.HostName
import com.ventouxlabs.netlens.core.network.SharedHost
import com.ventouxlabs.netlens.feature.dns.engine.isValidDnsName
import com.ventouxlabs.netlens.feature.ping.engine.isValidPingHost
import com.ventouxlabs.netlens.feature.tls.engine.isValidTlsHost
import com.ventouxlabs.netlens.feature.traceroute.engine.isValidTracerouteHost
import com.ventouxlabs.netlens.feature.whois.engine.isValidWhoisDomain

internal enum class ShareTool(val route: String) {
    Ping(ToolDestination.Ping.route),
    Dns(ToolDestination.Dns.route),
    Tls(ToolDestination.Tls.route),
    Traceroute(ToolDestination.Traceroute.route),
    Whois(ToolDestination.Whois.route),
}

internal class ShareRun private constructor(val tool: ShareTool, val host: String, val options: String) {
    companion object {
        fun choices(host: String, original: SharedHost?): List<ShareRun> {
            if (!HostName.canRun(host)) return emptyList()
            val port = original?.takeIf { it.host == host }?.port ?: 443
            return ShareTool.entries.mapNotNull { tool ->
                if (ToolQuery.sanitize(tool.route, host) != host) return@mapNotNull null
                val supported = when (tool) {
                    ShareTool.Ping -> isValidPingHost(host)
                    ShareTool.Dns -> ':' !in host && isValidDnsName(host)
                    ShareTool.Tls -> port in 1..65535 && isValidTlsHost(host)
                    ShareTool.Traceroute -> isValidTracerouteHost(host)
                    ShareTool.Whois -> isIp(host) || isValidWhoisDomain(host)
                }
                val options = when (tool) {
                    ShareTool.Dns -> "A,AAAA"
                    ShareTool.Tls -> port.toString()
                    else -> ""
                }
                if (supported) ShareRun(tool, host, options) else null
            }
        }

        // Only called with hosts already validated by HostName.canRun.
        fun isIp(host: String) = ':' in host || host.all { it.isDigit() || it == '.' }
    }
}
