# Feature Modules

Each feature follows: `Screen.kt` + `ViewModel.kt` + `di/Module.kt` + `engine/` + `model/`

UI state: `MutableStateFlow<UiState>` exposed as `StateFlow`, updated via `.copy()`.
Pro-gating: share-export buttons gated via `LocalProStatus.current`.

## Module Index

| Module | Screen | Category | Cross-tool nav | History DAO |
|--------|--------|----------|---------------|-------------|
| feature:ipinfo | IpInfoScreen | NetworkInfo | yes | IpInfoHistoryDao |
| feature:whois | WhoisScreen | NetworkInfo | yes | WhoisHistoryDao |
| feature:celltower | CellTowerScreen | NetworkInfo | no | — |
| feature:posture | PostureScreen | NetworkInfo | no | — |
| feature:ping | PingScreen | Connectivity | no | PingHistoryDao |
| feature:diagnosis | DiagnosisScreen | Connectivity | yes (hands off to Ping, DNS, Traceroute, TLS, VPN status) | — |
| feature:dns | DnsLookupScreen | Connectivity | yes | DnsHistoryDao |
| feature:traceroute | TracerouteScreen | Connectivity | yes | TracerouteHistoryDao |
| feature:speedtest | SpeedTestScreen | Connectivity | no | SpeedTestHistoryDao |
| feature:lanscan | LanScanScreen | Discovery | yes | LanScanHistoryDao |
| feature:devices | DevicesScreen | Discovery | yes (hands off to Port Scan, WoL) | KnownDeviceDao, WatchedNetworkDao |
| feature:mdns | MdnsScreen | Discovery | no | MdnsHistoryDao |
| feature:wifi | WifiScreen | Discovery | no | — |
| feature:portscan | PortScanScreen | Discovery | yes | PortScanHistoryDao |
| feature:wifiaudit | WifiAuditScreen | Security | no | — |
| feature:vpnstatus | VpnStatusScreen | Security | no | — |
| feature:dnsleak | DnsLeakScreen | Security | no | — |
| feature:tls | TlsScreen | Security | yes | TlsHistoryDao |
| feature:httptester | HttpTesterScreen | Security | no | HttpTesterHistoryDao |
| feature:wol | WolScreen | Tools | no | WolHistoryDao |
| feature:monitor | MonitorScreen | Tools | no | EndpointDao |
| feature:ipcalc | IpCalcScreen | Tools | no | — |
| feature:netlog | NetLogScreen | Tools | no | NetworkEventDao |
| feature:history | HistoryScreen | Tools | yes | (reads all) |
| feature:widgetsettings | WidgetSettingsScreen | Tools | no | — |
| feature:lanthroughput | LanThroughputScreen | Connectivity | no | LanThroughputHistoryDao (completed runs only) |

**Release status:** v1.8.0 is a release candidate, not tagged or published
([what remains](../handoffs/unreleased-review-2026-12-07.md#remaining-release-steps)).

**Since v1.7.0:** Connection Diagnosis uses the default-network evidence reader and optional endpoint
probe from `core:network`, with no History storage. LAN Scan compares saved inventories and adds a
swipe-to-scan suggestion; Devices reads local alert history from `KnownDeviceDao`. Wi-Fi Coverage
compares completed sessions from `WifiSurveyDao` without changing either survey.

Connection Diagnosis runs the passive check when it opens and leads with a verdict
(`DiagnosisVerdict.kt`: `diagnose()` returns a `Verdict` of `Finding`s, each with optional `NextStep`
handoffs through `onNavigateToTool`); the endpoint check stays behind its button. Ping, DNS Lookup,
Traceroute and TLS Inspector show last and saved host chips (Ping and Traceroute also the gateway) from
their own `*SuggestionsViewModel`, ordered by `orderHostSuggestions` in `core:ui`; chips only fill the
field, and a saved TLS chip also fills the port. Permission prompts for Wi-Fi, Cell Tower, LAN Scan and Devices
go through `rememberPermissionGate` in `core:ui`.

**DNS Lookup:** `DnsResolver` returns one `DnsTypeResult` per requested type: a `Response` (response
code, flags, server, elapsed time, answer and authority records) or a `TransportError`.
`DnsResponseMapper` is the pure dnsjava `Message` mapper; it flattens server text and caps each
section. History keeps only answered records of the requested type, as `TYPE: value` strings.

## Pro-Gating Patterns

1. **`ResultActions`** (`core:ui`) — 14 screens. The shared TopAppBar copy/share row.
   `isPro` is a **required** parameter with no default, so a call site cannot omit the
   gate and silently expose the Pro-only share action.
2. **Nullable lambda** — LanScan, mDNS: `onShareResults: (() -> Unit)?`, null when not Pro.
   Used where callbacks are threaded through a stateless `Content` composable. LanScan has
   three export targets (results, event, saved inventory); its event row interleaves a
   BookmarkAdd button between copy and share, so it cannot adopt `ResultActions` without
   reordering the UI.
3. **Boolean parameter** — WiFi: `isPro` param to `WifiContent` gating the channel graph and channel rating
   (non-action UI, so neither pattern above applies).

## Result Export

18 tool ViewModels expose `buildExportText(): String` — Ping, Traceroute, DNS, PortScan,
WHOIS, HttpTester, LanScan, TLS, IpInfo, IpCalc, mDNS, SpeedTest, WiFi, WifiSurvey,
CellTower, Devices, DnsLeak, VpnStatus.

Screens render the buttons via `ResultActions` (`core:ui`) and perform the export with
`ResultExporter.shareAsText()` / `copyToClipboard()` (`core:network/export/`).
NetLog is the exception: a dropdown menu item exporting JSON, not the shared row.
