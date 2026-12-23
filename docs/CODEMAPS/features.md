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
| feature:wol | WolScreen | Tools | no (opened filled in from Devices, History or a link) | WolHistoryDao |
| feature:monitor | MonitorScreen | Tools | no | EndpointDao |
| feature:ipcalc | IpCalcScreen | Tools | no | — |
| feature:netlog | NetLogScreen | Tools | no | NetworkEventDao |
| feature:history | HistoryScreen | Tools | yes | (reads all) |
| feature:widgetsettings | WidgetSettingsScreen | Tools | no | — |
| feature:lanthroughput | LanThroughputScreen | Connectivity | no | LanThroughputHistoryDao (completed runs only) |

**Release status:** the latest release is v1.8.0 ([release handoff](../handoffs/release-v1.8.0-2026-12-23.md)).

**Since v1.7.0:** Connection Diagnosis uses the default-network evidence reader and optional endpoint
probe from `core:network`, with no History storage. LAN Scan compares saved inventories and adds a
swipe-to-scan suggestion; Devices reads local alert history from `KnownDeviceDao`. Wi-Fi Coverage
compares completed sessions from `WifiSurveyDao` without changing either survey.

Connection Diagnosis runs the passive check when it opens and leads with a verdict
(`DiagnosisVerdict.kt`: `diagnose()` returns a `Verdict` of `Finding`s, each with optional `NextStep`
handoffs through `onNavigateToTool`); the endpoint check stays behind its button. Ping, DNS Lookup,
Traceroute and TLS Inspector show last and saved host chips (Ping and Traceroute also the gateway) from
their own `*SuggestionsViewModel`, ordered by `orderHostSuggestions` in `core:ui`; chips only fill the
field, and a saved TLS chip also fills the port. A Paste chip reads the clipboard only on tap. Permission prompts for Wi-Fi, Cell Tower, LAN Scan and Devices
go through `rememberPermissionGate` in `core:ui`.

**Connection Diagnosis reports:** text (`DiagnosisReport.kt`), CSV (`DiagnosisCsv.kt`) and a summary with the
latest saved Ping, DNS, TLS and Traceroute statistics (`diagnosisSummary` in `DiagnosisHistory.kt`). None
includes hosts, IP addresses or Wi-Fi names.

**LAN Scan:** `latestSavedSummary` (`SavedScanSummary.kt`) shows what changed between the latest two saved
scans of the same verified network.

**Devices:** `DeviceDetailSheet` opens Port Scan and Wake-on-LAN filled in; both buttons are disabled while
the sheet has unsaved edits. Watch identity and scheduling are described in the
[December 19 handoff](../handoffs/watch-by-identity-2026-12-19.md).

**Wi-Fi Analyzer:** `ChannelRater` rates each 20 MHz channel of one band from the last scan, by signal and
overlap. `ChannelGraphLayout` places the graph's curves with the same `ChannelRater.occupiedRange`. `WifiReportDialog` previews the network CSV and the survey comparison; Copy is free, Share is Pro.

**Traceroute:** **Measure hops** (`MeasuringRound.kt`) repeats the trace's probe once per hop and pings each
known address, up to 10 rounds. Addresses found later are kept at their hop, up to 3 per hop and 10 per
trace. History keeps the original trace.

**Home:** `StartHereRow` suggests Connection Diagnosis or LAN Scan; it only opens the tool.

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
