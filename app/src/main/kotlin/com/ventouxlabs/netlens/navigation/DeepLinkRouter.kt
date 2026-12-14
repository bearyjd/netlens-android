package com.ventouxlabs.netlens.navigation

import android.content.Intent
import android.net.Uri

// Every ToolDestination route must appear here as its own path (guarded by
// DeepLinkRouterTest), plus "home" and the widget aliases at the end.
private val PATH_TO_ROUTE = mapOf(
    "home" to "home",
    "ipinfo" to ToolDestination.IpInfo.route,
    "ping" to ToolDestination.Ping.route,
    "dns" to ToolDestination.Dns.route,
    "dnsleak" to ToolDestination.DnsLeak.route,
    "lanscan" to ToolDestination.LanScan.route,
    "devices" to ToolDestination.Devices.route,
    "portscan" to ToolDestination.PortScan.route,
    "traceroute" to ToolDestination.Traceroute.route,
    "whois" to ToolDestination.Whois.route,
    "tls" to ToolDestination.Tls.route,
    "httptester" to ToolDestination.HttpTester.route,
    "wol" to ToolDestination.Wol.route,
    "monitor" to ToolDestination.Monitor.route,
    "netlog" to ToolDestination.NetLog.route,
    "widgetsettings" to ToolDestination.WidgetSettings.route,
    "settings" to ToolDestination.Settings.route,
    "posture" to ToolDestination.Posture.route,
    "vpnstatus" to ToolDestination.VpnStatus.route,
    "diagnosis" to ToolDestination.Diagnosis.route,
    "wifiaudit" to ToolDestination.WifiAudit.route,
    "speedtest" to ToolDestination.SpeedTest.route,
    // Opens the empty form only. LAN Throughput takes no query, so a link can never prefill a host or
    // start a test; Start stays an explicit tap.
    "lanthroughput" to ToolDestination.LanThroughput.route,
    "mdns" to ToolDestination.Mdns.route,
    "wifi" to ToolDestination.WifiAnalyzer.route,
    "celltower" to ToolDestination.CellTower.route,
    "ipcalc" to ToolDestination.IpCalc.route,
    "history" to ToolDestination.History.route,
    "latency" to ToolDestination.Ping.route,
    "scan" to ToolDestination.LanScan.route,
)

// Routes whose NavHost entry takes "?query={query}", derived from ToolDestination.queryKind.
// Other routes get the bare route and the query is dropped silently.
internal val ROUTES_WITH_QUERY = ToolDestination.entries.filter { it.acceptsQuery }.map { it.route }.toSet()

internal fun resolveRoute(
    scheme: String?,
    host: String?,
    path: String?,
    query: String? = null,
): String? {
    if (scheme != "netlens" || host != "feature") return null
    val baseRoute = path?.let { PATH_TO_ROUTE[it] } ?: return null
    val trimmed = query?.takeIf { it.isNotEmpty() }
    return if (trimmed != null && baseRoute in ROUTES_WITH_QUERY) {
        "$baseRoute?query=${Uri.encode(trimmed)}"
    } else {
        baseRoute
    }
}

fun Intent.resolveDeepLinkRoute(): String? {
    val uri = data ?: return null
    // Widget deep-link helpers use semantic keys (?host=…, ?device=…, ?server=…).
    // Pick the first param's value — the destination's NavHost entry consumes it
    // as a single "query" arg regardless of source key.
    val queryValue = uri.queryParameterNames.firstOrNull()?.let { uri.getQueryParameter(it) }
    return resolveRoute(uri.scheme, uri.host, uri.pathSegments.firstOrNull(), queryValue)
}
