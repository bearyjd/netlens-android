# Architecture

Package: `com.ventouxlabs.netlens`

Release status: the latest release is v1.8.0 ([release handoff](../handoffs/release-v1.8.0-2026-12-23.md)).

## Module Graph

```
app (single Activity)
├── feature:*           (all apply netlens.android.feature = library + compose +
│                        hilt + lifecycle + nav + core:billing + core:ui;
│                        per-tool index lives in features.md, not duplicated here)
├── widget              (Glance home screen widget; pure derivations extracted to
│                        WidgetSnapshot.kt / WidgetRefresh.kt for JVM testing)
├── core:network        (connectivity, SSRF guard, ResultExporter, csvCell, DisplayText.flatten —
│                        sanitises network-supplied names at ingestion; ProbeInterceptionDetector —
│                        spots a VPN that answers probes itself, ask it before trusting unbound probes;
│                        both its answers describe unbound traffic;
│                        LocalNetworkAccess / LocalTargetAccess — whether Android 17 blocks the LAN
│                        or one target, ask before probing and again before saving)
├── core:iperf          (LAN throughput engine used by feature:lanthroughput: libiperf 3.22.1 is fetched
│                        at build time and SHA-256 verified, or taken from -Piperf.srcDir for F-Droid, and patched with a per-socket hook, then built
│                        with a JNI bridge for arm64-v8a and x86_64. LanTargetPolicy admits only a
│                        numeric RFC 1918 host on the Wi-Fi link's own subnet and refuses under a
│                        VPN; ThroughputEngine runs one test at a time and cancel waits for the
│                        native session to unwind. The bridge sweeps sockets libiperf leaks on cancel)
├── core:data           (Room database, migrations, local preferences; see data.md)
├── core:scan           (LAN scan engines + DeviceDiscoveryPipeline (Lite = background sweep,
│                        Standard = foreground scan; owns device merge/fingerprint ordering;
│                        callers own LAN binding and network identity)
│                        + LanNetworkBinder (process-wide, reference-counted, singleton;
│                        user-started scans only, never background work)
│                        + DeviceInventoryRepository + NewDeviceNotifier
│                        + NetworkIdentity / GatewayIdentityProbe (names a network by its router's
│                        MAC, or by its self-signed certificate key when Android hides the MAC)
│                        + port/service domain: PortScanner, PortResult, PortRiskLevel,
│                        WellKnownPorts, ServiceLauncher, ServiceIntentLauncher)
├── core:billing        (ProStatus interface, LocalProStatus)
├── core:ui             (StatusColors, Spacing, StampChip, StatItem, UiText,
│                        ResultActions — the shared TopAppBar copy/share row, 14 screens;
│                        PermissionGate — PermissionStatus, rememberPermissionGate,
│                        openAppSettings; LocalNetworkBlockedNotice (Android 17 blocks the LAN);
│                        HostSuggestions — orderHostSuggestions, host chips, tap-only Paste;
│                        IpVersionChips — over core:network's IpVersion)
├── core:oui            (MAC vendor lookup)
└── baselineprofile     (Macrobenchmark profile generation)

test-only, never on a runtime classpath (consumed via testImplementation):
  core:scan-testing     (Fake* engine doubles incl. FakePortScanner, FakeDeviceDiscoveryPipeline)
  core:data-testing     (FakeNetworkEventDao)
  core:network-testing  (SsrfRedirectProbe, FakeProbeInterceptionDetector,
                         FakeLocalNetworkAccess, TestLocalTargetAccess)
```

**Feature modules must not depend on each other.** The graph is flat: `feature:* → core:*`
only, enforced as of PR #129 — `feature:lanscan` previously pulled in the whole of
`feature:portscan` for nine shared port types, which put portscan's UI, DI graph and
strings on lanscan's runtime classpath. Anything two features both need goes in `core:*`.

`:baselineprofile` is included in [`settings.gradle.kts`](../../settings.gradle.kts).

## Entry Points

- `MainActivity` — single `@AndroidEntryPoint` Activity
- `ShareActivity` — "Send to NetLens": takes one `ACTION_SEND` `text/plain` text, keeps only the host and
  explicit port, and shows `ShareChooser`; nothing runs before **Run**
- `ConnectionTileService` ("Check connection", passive) and `PostureTileService` — Quick Settings tiles
- Launcher shortcuts — `app/src/main/shortcuts/shortcuts.xml`, generated per variant with a literal package
  in `app/build.gradle.kts`; each opens a `netlens://feature/…` link
- `NetLensApp` — root Composable, hosts scaffold + NavHost
- `NetLensNavHost` — routes `ToolDestination` enum entries to screens
- `HomeScreen` — grid grouped by `ToolCategory`

## Product Flavors

| Flavor | Purpose | Billing |
|--------|---------|---------|
| `foss` | F-Droid / source builds | Pro always on |
| `gplay`| Google Play | In-app purchase (`pro_unlock`) |

Flavor sources: `app/src/foss/` and `app/src/gplay/` (BillingModule + GplayProStatus).

## DI (Hilt)

- `@HiltAndroidApp` on `NetLensApplication`
- `@AndroidEntryPoint` on `MainActivity`
- `@HiltViewModel` on all ViewModels
- Feature DI: `@InstallIn(ViewModelComponent)` or `SingletonComponent`
- ProStatus: `CompositionLocalProvider(LocalProStatus provides proStatus)` in MainActivity

## Convention Plugins (build-logic/)

| Plugin | Applies |
|--------|---------|
| `netlens.android.application` | AGP app + Kotlin + SDK targets |
| `netlens.android.library` | AGP library + Kotlin + SDK targets |
| `netlens.android.compose` | Compose compiler + BOM + Material3 |
| `netlens.hilt` | Hilt + KSP |
| `netlens.android.feature` | library + compose + hilt + lifecycle + nav + billing + core:ui |
| `netlens.android.screenshot` | Paparazzi composition smoke tests (no golden images) |
| `netlens.android.robolectric` | Opt-in Robolectric (JUnit4) for Room, widget lifecycle, and framework-bound Compose interaction tests |

## Navigation

String-based routes via `ToolDestination` enum. Cross-tool navigation via `onNavigateToTool: (route, query) -> Unit`. Deep links resolved in `MainActivity.onNewIntent`.

`ToolDestination.queryKind` says what a route's `query` holds. `ToolQuery.sanitize` vets hosts, URLs and
MACs for links and handoffs alike, and a value that fails leaves the field empty; CIDR and search text pass
through unchanged. A route only fills a field (IP Calculator also calculates, offline). Starting a run
goes through `RunRequests`: an in-memory request tied to one navigation entry and host and consumed once,
which a link cannot create. Wake-on-LAN also takes a `broadcast` argument, set only by a History re-run.

## SDK Targets

The Android [application](../../build-logic/convention/src/main/kotlin/AndroidApplicationConventionPlugin.kt)
and [library](../../build-logic/convention/src/main/kotlin/AndroidLibraryConventionPlugin.kt)
convention plugins define SDK and JVM targets.
