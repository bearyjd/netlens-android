package com.ventouxlabs.netlens.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ManageHistory
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.ui.graphics.vector.ImageVector

enum class ToolCategory(val label: String) {
    NetworkInfo("Network Info"),
    Connectivity("Connectivity"),
    Discovery("Discovery"),
    Security("Security & Web"),
    Tools("Tools"),
}

/** What a tool's `query` navigation argument holds. [None] means the route takes no query. */
enum class QueryKind { None, Host, Url, Cidr, Search, Mac }

enum class ToolDestination(
    val route: String,
    val icon: ImageVector,
    val label: String,
    val description: String,
    val category: ToolCategory,
    val isVisibleInGrid: Boolean = true,
    val queryKind: QueryKind = QueryKind.None,
) {
    Posture(
        route = "posture",
        icon = Icons.Default.Shield,
        label = "Security Posture",
        description = "Network security score",
        category = ToolCategory.NetworkInfo,
        isVisibleInGrid = false,
    ),
    IpInfo(
        route = "ipinfo",
        icon = Icons.Default.Language,
        label = "IP Info",
        description = "Public IP & geolocation",
        category = ToolCategory.NetworkInfo,
    ),
    Whois(
        route = "whois",
        icon = Icons.Default.Search,
        label = "WHOIS",
        description = "Domain & IP ownership",
        category = ToolCategory.NetworkInfo,
        queryKind = QueryKind.Host,
    ),
    Ping(
        route = "ping",
        icon = Icons.Default.NetworkPing,
        label = "Ping",
        description = "Latency & reachability",
        category = ToolCategory.Connectivity,
        queryKind = QueryKind.Host,
    ),
    Diagnosis(
        route = "diagnosis",
        icon = Icons.Default.Monitor,
        label = "Connection Diagnosis",
        description = "Android connection and sign-in status",
        category = ToolCategory.Connectivity,
    ),
    Dns(
        route = "dns",
        icon = Icons.Default.Dns,
        label = "DNS Lookup",
        description = "Query DNS records",
        category = ToolCategory.Connectivity,
        queryKind = QueryKind.Host,
    ),
    Traceroute(
        route = "traceroute",
        icon = Icons.AutoMirrored.Filled.AltRoute,
        label = "Traceroute",
        description = "Trace network path",
        category = ToolCategory.Connectivity,
        queryKind = QueryKind.Host,
    ),
    SpeedTest(
        route = "speedtest",
        icon = Icons.Default.Speed,
        label = "Speed Test",
        description = "Measure network speed",
        category = ToolCategory.Connectivity,
    ),
    LanThroughput(
        route = "lanthroughput",
        icon = Icons.Default.NetworkCheck,
        label = "LAN Throughput",
        description = "Test speed to a local iPerf3 server",
        category = ToolCategory.Connectivity,
    ),
    LanScan(
        route = "lanscan",
        icon = Icons.Default.Router,
        label = "LAN Scan",
        description = "Discover local devices",
        category = ToolCategory.Discovery,
        queryKind = QueryKind.Cidr,
    ),
    Devices(
        route = "devices",
        icon = Icons.Default.Devices,
        label = "Devices",
        description = "Inventory & watch alerts",
        category = ToolCategory.Discovery,
        queryKind = QueryKind.Search,
    ),
    Mdns(
        route = "mdns",
        icon = Icons.Default.Wifi,
        label = "mDNS Browser",
        description = "Find .local services",
        category = ToolCategory.Discovery,
    ),
    WifiAnalyzer(
        route = "wifi",
        icon = Icons.Default.WifiFind,
        label = "WiFi Analyzer",
        description = "Scan & analyze WiFi",
        category = ToolCategory.Discovery,
    ),
    PortScan(
        route = "portscan",
        icon = Icons.Default.Security,
        label = "Port Scanner",
        description = "Scan open ports",
        category = ToolCategory.Discovery,
        queryKind = QueryKind.Host,
    ),
    WifiAudit(
        route = "wifiaudit",
        icon = Icons.Default.GppGood,
        label = "Wi-Fi Audit",
        description = "Security audit on join",
        category = ToolCategory.Security,
    ),
    CellTower(
        route = "celltower",
        icon = Icons.Default.CellTower,
        label = "Cell Tower",
        description = "Signal metrics & neighbors",
        category = ToolCategory.NetworkInfo,
    ),
    VpnStatus(
        route = "vpnstatus",
        icon = Icons.Default.VpnLock,
        label = "VPN Status",
        description = "Tunnel state & leak check",
        category = ToolCategory.Security,
    ),
    DnsLeak(
        route = "dnsleak",
        icon = Icons.Default.GppMaybe,
        label = "DNS Leak Test",
        description = "Detect DNS query leaks",
        category = ToolCategory.Security,
    ),
    Tls(
        route = "tls",
        icon = Icons.Default.Lock,
        label = "TLS Inspector",
        description = "Inspect certificates",
        category = ToolCategory.Security,
        queryKind = QueryKind.Host,
    ),
    HttpTester(
        route = "httptester",
        icon = Icons.Default.Http,
        label = "HTTP Tester",
        description = "Send HTTP requests",
        category = ToolCategory.Security,
        queryKind = QueryKind.Url,
    ),
    Wol(
        route = "wol",
        icon = Icons.Default.Power,
        label = "Wake-on-LAN",
        description = "Wake network devices",
        category = ToolCategory.Tools,
        queryKind = QueryKind.Mac,
    ),
    Monitor(
        route = "monitor",
        icon = Icons.Default.Monitor,
        label = "Endpoint Monitor",
        description = "Track uptime status",
        category = ToolCategory.Tools,
    ),
    IpCalc(
        route = "ipcalc",
        icon = Icons.Default.Calculate,
        label = "IP Calculator",
        description = "Subnet & CIDR calculator",
        category = ToolCategory.Tools,
        queryKind = QueryKind.Cidr,
    ),
    NetLog(
        route = "netlog",
        icon = Icons.Default.History,
        label = "Network Log",
        description = "Connection history",
        category = ToolCategory.Tools,
    ),
    History(
        route = "history",
        icon = Icons.Default.ManageHistory,
        label = "History",
        description = "Past scan results",
        category = ToolCategory.Tools,
    ),
    WidgetSettings(
        route = "widgetsettings",
        icon = Icons.Default.Widgets,
        label = "Widget Settings",
        description = "Customize home screen widget",
        category = ToolCategory.Tools,
        isVisibleInGrid = false,
    ),
    Settings(
        route = "settings",
        icon = Icons.Default.Settings,
        label = "Settings",
        description = "Theme & app preferences",
        category = ToolCategory.Tools,
        isVisibleInGrid = false,
    ),
    ;

    val acceptsQuery: Boolean get() = queryKind != QueryKind.None

    /** NavHost pattern for routes that take a query; the bare route otherwise. */
    val navPattern: String get() = if (acceptsQuery) "$route?query={query}" else route

    companion object {
        fun fromRoute(route: String): ToolDestination? = entries.firstOrNull { it.route == route }

        val byCategory: Map<ToolCategory, List<ToolDestination>> =
            entries.groupBy { it.category }
    }
}
