package com.ventouxlabs.netlens.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.ventouxlabs.netlens.feature.devices.DevicesScreen
import com.ventouxlabs.netlens.feature.dns.DnsLookupScreen
import com.ventouxlabs.netlens.feature.dnsleak.DnsLeakScreen
import com.ventouxlabs.netlens.feature.history.HistoryScreen
import com.ventouxlabs.netlens.feature.httptester.HttpTesterScreen
import com.ventouxlabs.netlens.feature.ipinfo.IpInfoScreen
import com.ventouxlabs.netlens.feature.posture.PostureScreen
import com.ventouxlabs.netlens.feature.posture.model.PostureFactor
import com.ventouxlabs.netlens.feature.lanthroughput.LanThroughputScreen
import com.ventouxlabs.netlens.feature.speedtest.SpeedTestScreen
import com.ventouxlabs.netlens.feature.lanscan.LanScanScreen
import com.ventouxlabs.netlens.feature.mdns.MdnsScreen
import com.ventouxlabs.netlens.feature.monitor.MonitorScreen
import com.ventouxlabs.netlens.feature.netlog.NetLogScreen
import com.ventouxlabs.netlens.feature.ping.PingScreen
import com.ventouxlabs.netlens.feature.traceroute.TracerouteScreen
import com.ventouxlabs.netlens.feature.portscan.PortScanScreen
import com.ventouxlabs.netlens.feature.tls.TlsScreen
import com.ventouxlabs.netlens.feature.vpnstatus.VpnStatusScreen
import com.ventouxlabs.netlens.feature.diagnosis.DiagnosisScreen
import com.ventouxlabs.netlens.feature.ipcalc.IpCalcScreen
import com.ventouxlabs.netlens.feature.whois.WhoisScreen
import com.ventouxlabs.netlens.feature.widgetsettings.WidgetSettingsScreen
import com.ventouxlabs.netlens.feature.wifi.WifiScreen
import com.ventouxlabs.netlens.feature.wifiaudit.WifiAuditScreen
import com.ventouxlabs.netlens.feature.celltower.CellTowerScreen
import com.ventouxlabs.netlens.feature.wol.WolScreen
import com.ventouxlabs.netlens.ui.home.HomeScreen
import com.ventouxlabs.netlens.ui.settings.SettingsScreen

@Composable
internal fun NetLensNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    shareChooser: (@Composable ((ShareRun) -> Unit) -> Unit)? = null,
) {
    val runs = androidx.compose.runtime.remember(navController) { RunRequests<androidx.navigation.NavBackStackEntry>() }
    fun navigate(route: String, query: String, history: Boolean = false, options: String? = null, prefillOnly: Boolean = false) {
        // The query is network-supplied (an mDNS name, a DNS answer, a traceroute hop), so it is
        // vetted for its destination before it becomes a route — encoding alone keeps the route
        // well-formed but still hands the target tool whatever the network said.
        val destination = ToolDestination.fromRoute(route)
        if (destination != null) {
            val target = if (destination.acceptsQuery) {
                // Only History knows the broadcast address a wake was sent to; links never set it.
                val broadcast = if (destination == ToolDestination.Wol && history) ToolQuery.sanitizeIpv4(options) else null
                "$route?query=${Uri.encode(ToolQuery.sanitize(route, query))}" +
                    broadcast?.let { "&broadcast=$it" }.orEmpty()
            } else {
                route
            }
            navController.navigate(target) { launchSingleTop = true }
            if (!prefillOnly) {
                navController.currentBackStackEntry?.let { entry ->
                    runs.offer(entry, route, query, history, options)
                }
            }
        }
    }

    val navigateToTool: (String, String) -> Unit = { route, query -> navigate(route, query) }

    NavHost(
        navController = navController,
        startDestination = if (shareChooser == null) "home" else "share",
        modifier = modifier,
    ) {
        if (shareChooser != null) {
            composable("share") { chooserEntry ->
                shareChooser { request ->
                    if (navController.currentBackStackEntry === chooserEntry) {
                        val route = request.tool.route
                        navController.navigate("$route?query=${Uri.encode(request.host)}")
                        navController.currentBackStackEntry?.let { runs.offerShare(it, request) }
                    }
                }
            }
        }
        composable("home") {
            HomeScreen(
                onToolClick = { tool ->
                    navController.navigate(tool.route) {
                        launchSingleTop = true
                    }
                },
                onSettingsClick = {
                    navController.navigate(ToolDestination.Settings.route) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(ToolDestination.Settings.route) {
            SettingsScreen(
                onBack = navController::popBackStack,
                onOpenWidgetSettings = {
                    navController.navigate(ToolDestination.WidgetSettings.route) {
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(ToolDestination.Posture.route) {
            PostureScreen(
                onBack = navController::popBackStack,
                onFactorClick = { factor ->
                    val route = when (factor) {
                        PostureFactor.Encryption -> ToolDestination.WifiAnalyzer.route
                        PostureFactor.DeviceCount -> ToolDestination.LanScan.route
                        PostureFactor.VpnStatus -> ToolDestination.VpnStatus.route
                    }
                    route?.let { navController.navigate(it) { launchSingleTop = true } }
                },
            )
        }
        composable(ToolDestination.VpnStatus.route) {
            VpnStatusScreen(
                onBack = navController::popBackStack,
                onOpenDnsLeak = {
                    navController.navigate(ToolDestination.DnsLeak.route) { launchSingleTop = true }
                },
            )
        }
        composable(ToolDestination.Diagnosis.route) {
            DiagnosisScreen(
                onBack = navController::popBackStack,
                onNavigateToTool = navigateToTool,
                onAddTile = com.ventouxlabs.netlens.tile.rememberAddConnectionTile(),
            )
        }
        composable(ToolDestination.DnsLeak.route) { DnsLeakScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.IpInfo.route) { IpInfoScreen(onBack = navController::popBackStack, onNavigateToTool = navigateToTool) }
        composable(
            route = ToolDestination.LanScan.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            LanScanScreen(
                onBack = navController::popBackStack,
                initialCidr = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = navigateToTool,
            )
        }
        composable(
            route = ToolDestination.Devices.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            DevicesScreen(
                onBack = navController::popBackStack,
                initialQuery = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = { route, query -> navigate(route, query, prefillOnly = true) },
            )
        }
        composable(
            route = ToolDestination.PortScan.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            PortScanScreen(
                onBack = navController::popBackStack,
                initialHost = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = navigateToTool,
            )
        }
        composable(
            route = ToolDestination.Dns.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            DnsLookupScreen(
                takeRun = { runs.take(entry, it) },
                onBack = navController::popBackStack,
                initialDomain = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = navigateToTool,
            )
        }
        composable(
            route = ToolDestination.Ping.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            PingScreen(
                takeRun = { runs.take(entry, it) },
                onBack = navController::popBackStack,
                initialHost = entry.arguments?.getString("query")?.ifEmpty { null },
            )
        }
        composable(
            route = ToolDestination.Traceroute.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            TracerouteScreen(
                takeRun = { runs.take(entry, it) },
                onBack = navController::popBackStack,
                initialHost = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = { route, query -> navigate(route, query, prefillOnly = true) },
            )
        }
        composable(
            route = "${ToolDestination.Wol.navPattern}&broadcast={broadcast}",
            arguments = listOf(
                navArgument("query") { type = NavType.StringType; defaultValue = "" },
                navArgument("broadcast") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            WolScreen(
                onBack = navController::popBackStack,
                initialMac = entry.arguments?.getString("query")?.ifEmpty { null },
                initialBroadcastIp = entry.arguments?.getString("broadcast")?.ifEmpty { null },
            )
        }
        composable(
            route = ToolDestination.Tls.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            TlsScreen(
                takeRun = { runs.take(entry, it) },
                onBack = navController::popBackStack,
                initialHost = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = navigateToTool,
            )
        }
        composable(
            route = ToolDestination.Whois.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            WhoisScreen(
                takeRun = { runs.take(entry, it) },
                onBack = navController::popBackStack,
                initialQuery = entry.arguments?.getString("query")?.ifEmpty { null },
                onNavigateToTool = navigateToTool,
            )
        }
        composable(
            route = ToolDestination.HttpTester.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            HttpTesterScreen(
                onBack = navController::popBackStack,
                initialUrl = entry.arguments?.getString("query")?.ifEmpty { null },
            )
        }
        composable(
            route = ToolDestination.IpCalc.navPattern,
            arguments = listOf(navArgument("query") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            IpCalcScreen(
                onBack = navController::popBackStack,
                initialInput = entry.arguments?.getString("query")?.ifEmpty { null },
            )
        }
        composable(ToolDestination.Mdns.route) { MdnsScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.SpeedTest.route) { SpeedTestScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.LanThroughput.route) { LanThroughputScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.WifiAnalyzer.route) { WifiScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.WifiAudit.route) { WifiAuditScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.CellTower.route) { CellTowerScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.NetLog.route) { NetLogScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.Monitor.route) { MonitorScreen(onBack = navController::popBackStack) }
        composable(ToolDestination.History.route) {
            HistoryScreen(
                onRerun = { navigate(it.toolRoute, it.rerunQuery, history = true, options = it.runOptions) },
                onBack = navController::popBackStack,
                onNavigateToTool = navigateToTool,
            )
        }
        composable(ToolDestination.WidgetSettings.route) { WidgetSettingsScreen(onBack = navController::popBackStack) }
    }
}
