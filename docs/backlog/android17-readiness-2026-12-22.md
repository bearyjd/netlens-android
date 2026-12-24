# X5 Android 17 readiness spike (desk part)

Scope: X5 in the [next-phase proposal](next-phase-roadmap-proposal-2026-12-17.md).
This is the spike, not the bump. targetSdk stays 36 until the Play deadline for 37
is published. The desk part was written without a device; results from a Pixel 8 Pro follow in the
sections dated December 22 and 24, and rows not listed there are still open.

## What is settled

- **Permission name.** `android.permission.ACCESS_LOCAL_NETWORK` is in the API 37.0
  and 37.1 `android.jar` and absent from API 36 (checked in the installed SDK). The
  manifest does not declare it today, which is correct for target 36 (see the December 24 results).
- **Share grants.** Both FileProvider shares already set an explicit
  `FLAG_GRANT_READ_URI_PERMISSION` and a `ClipData` on the inner `ACTION_SEND`:
  `DiagnosisCsvShare.kt` and `WifiReportDialog.kt`. `ResultExporter` shares text only
  (no URI). Nothing to change.
- **Widget bitmap limits.** Every Glance `ImageProvider` uses a resource drawable; no
  widget code passes a `Bitmap`. RemoteViews bitmap-memory limits do not apply.
- **Orientation and resizability.** No activity sets `screenOrientation`,
  `resizeableActivity` or `requestedOrientation`. The large-screen rule that ignores
  those attributes has nothing to override. Layout quality on a tablet or a
  desktop window is still a device check (below).
- **CT and the TLS inspector.** `TlsInspectorImpl` uses the platform socket factory
  and trust (the name check runs after the handshake, see the TLS learnings), and the
  network security config sets only `cleartextTrafficPermitted="false"`. If the
  platform enforces Certificate Transparency for the target, a certificate without
  SCTs would fail the handshake instead of being shown. Whether 37 enforces CT by
  default is **unverified**; check it with a target-37 build against a host with a
  CT-less public certificate. If it does, the inspector must report "rejected by
  Certificate Transparency" as a finding, not a connection failure.
- **compileSdk.** App code builds at 36; Paparazzi 1.3.5 does not. See the
  [compileSdk section](#compilesdk-35-against-targetsdk-36).

## Local-network surface

Every path that reaches a LAN address. At target 37, a denied permission is expected
to look like a timeout or `EPERM`. No main-source file handles `EPERM` or `EACCES`
today, so every row below would report a denial as "down", "closed" or "no devices".

| Path | Primitive | Code | Expected under denial | Notes |
|---|---|---|---|---|
| LAN scan sweep | `InetAddress.isReachable` (ICMP or TCP 7) | `core/scan/.../SubnetScannerImpl.kt:36` | Every host "down" | The highest-impact false negative |
| ARP read | `/proc/net/arp` file read | `core/scan/.../ArpTableReader.kt:41` | Probably unaffected (not a socket) | Readability already varies by release and state |
| mDNS (scan and tool) | `NsdManager` discover/resolve | `core/scan/.../LanMdnsScannerImpl.kt`, `feature/mdns/.../MdnsScannerImpl.kt` | Unknown: system service, not an app socket | Device check |
| SSDP | `DatagramSocket` multicast M-SEARCH | `core/scan/.../SsdpScanner.kt:53` | No replies (timeout) | |
| NetBIOS | `DatagramSocket` unicast UDP 137 | `core/scan/.../NetBiosProber.kt:22` | No names | |
| Port scan | TCP `Socket.connect` | `core/scan/.../PortScannerImpl.kt:48` | All "closed/filtered" | |
| Gateway identity probe | TCP + TLS to gateway | `core/scan/.../GatewayIdentityProbe.kt:87` | No certificate key | Watch then falls back to `CouldNotVerify` |
| Wake-on-LAN | UDP broadcast | `feature/wol/.../WolSenderImpl.kt:54` | Send fails or silently drops | L3 depends on this |
| LAN throughput | native iperf3 sockets | `core/iperf/NativeIperf.kt` | Connect failure | Unverified whether gating covers native sockets |
| Ping, traceroute | `ping` subprocess (ICMP datagram) | `feature/ping/.../PingerImpl.kt:41`, `feature/traceroute/.../TracerImpl.kt:153` | **Unverified**: ICMP gating not documented | Kill rule: "may be blocked", never "down" |
| Widget latency | `ping` subprocess + TCP 53 | `widget/.../PingMeasurement.kt:14`, `WidgetRefreshWorker.kt:361` | Missing latency | Only when the target resolver/gateway is on the LAN |
| TLS, WHOIS, HTTP, speed test | TCP to user-chosen host | `feature/tls`, `feature/whois`, `feature/speedtest` | Fails only for a LAN target | Public targets unaffected |

Background: `DeviceWatchWorker` runs a lite LAN sweep from WorkManager. Desk reading of
`WatchRunner` shows a denied sweep cannot forge an alert: an unverifiable network
gives `CouldNotVerify` and an empty sweep adds no new devices. Whether the permission
can be granted for background use at all is a device check.

## compileSdk 35 against targetSdk 36

The repo compiles against 35 and targets 36. Raising both convention plugins to
`compileSdk = 36` (AGP 8.10.1, JDK 17, 2026-12-22) gave:

- `assembleFossDebug` and `assembleGplayDebug`: pass. No source change needed.
- Unit tests: everything except Paparazzi passes. **All 98 Paparazzi render tests
  fail** in 13 modules with `NoSuchElementException` in
  `Renderer.configureBuildProperties`. The same `ResultActionsRenderTest` passes
  4 of 4 at compileSdk 35, so the bump is the cause. Paparazzi 1.3.5 is the last
  stable release; only 2.0.0 alphas (alpha06 latest) exist.
- Paparazzi 2.0.0-alpha06 could not be tried: its Gradle plugin needs a JVM 21 to run
  Gradle, and CI, release and F-Droid builds pin JDK 17.

So compileSdk 36 is blocked by test tooling, not by app code. Options, for the
maintainer: (a) stay on 35 until a stable Paparazzi supports 36; (b) move the build
JVM to 21 and adopt a 2.0 alpha, which also touches the F-Droid recipe; (c) drop the
Paparazzi smoke tests in favour of Robolectric compose tests. Staying on 35 is safe
while the target is 36; compileSdk must reach 37 before the target can.

Separately, `:app:lintFossDebug` fails with two errors on master too (lint is not in
the CI gate), unrelated to the bump:

- `StartActivityAndCollapseDeprecated` in `PostureTileService.onClick`: a false
  positive. The `Intent` overload is only called below API 34, but
  `@Suppress("DEPRECATION")` does not silence this lint ID. Fixed on this branch with
  `@SuppressLint`; lint now reports only the next error.
- `CoarseFineLocation` at `app/src/main/AndroidManifest.xml:9`: lint wants
  `ACCESS_COARSE_LOCATION` declared with FINE. Wi-Fi scan results need FINE, so this
  is a choice for the maintainer, not a mechanical fix: adding COARSE changes the
  runtime dialog and Play's Data safety answer.

## Device results so far (2026-12-22, Pixel 8 Pro, Android 17 / API 37.2)

Build `CP4A.261205.008.B2`, target-37 FOSS debug build (`com.ventouxlabs.netlens.debug`,
versionCode 28), phone on Wi-Fi 192.168.1.0/24, gateway 192.168.1.1.

**The permission.** `ACCESS_LOCAL_NETWORK` is `prot=dangerous`, so it is a runtime
permission. It belongs to the same group list as `ACCESS_FINE_LOCATION`. A fresh install
starts with it **not granted**. `pm grant` and `pm revoke` both work, and the change
applies within 5 s without restarting the process.

**Socket level.** Probes ran as the app's UID with `run-as` and toybox `nc`/`ping`.
The app was temporarily added to the power-save allowlist, because a never-launched app
is blocked from all network (`APP_STANDBY|APP_BACKGROUND`). Without that the probe
fails even for public hosts, and the result means nothing.

| Probe | Granted | Denied |
|---|---|---|
| TCP connect to the gateway :80 / :443 | connects | **timeout**, no errno |
| TCP connect to the gateway :53 | connects | connects (DNS looks exempt) |
| ICMP echo to the gateway | reply | **`sendmsg` EPERM**, fails fast |
| TCP 1.1.1.1:443, ICMP 1.1.1.1 | works | works (public traffic unaffected) |
| UDP send to 239.255.255.250:1900 / 224.0.0.251:5353 | EPERM | EPERM (toybox nc can't join a group, so this is inconclusive) |
| UDP broadcast to .255:9 | EACCES | EACCES (nc doesn't set SO_BROADCAST, so this is inconclusive) |

What this means for the classifier: a denied TCP probe can't be told apart from a host
that is down or filtered, because it returns no errno. A denied ICMP probe can, because
it returns EPERM. So the "blocked by permission" state has to come from
`checkSelfPermission`, not from socket errors. One granted run once returned EPERM for
the gateway ping while TCP worked. Three later grant/revoke cycles never repeated it.

**Not yet run:** every in-app path in the table below. They need the phone unlocked
with the app in the foreground. That includes revoking mid-scan, which on a real app
process is expected to kill the process, as revoking any runtime permission does.

## In-app results (2026-12-22, same Pixel 8 Pro)

The tools were opened with `netlens://feature/<tool>` links and the permission was set
with `pm grant` / `pm revoke`.

| Tool | Granted | Denied | What the user sees when denied |
|---|---|---|---|
| Ping to the gateway | 4/4 replies | 0/4 | "no reply seen, send not confirmed" four times; nothing about a permission |
| Ping to 1.1.1.1 | 4/4 | 4/4 | unaffected |
| Traceroute to 1.1.1.1 | hop 1 = gateway | hop 1 = gateway | unaffected (the gateway's ICMP time-exceeded reply still arrives) |
| Port scan, gateway, common ports | 4 open (53 and three others) | **1 open** (53) | **open ports reported as "Closed"** |
| LAN scan /24 | 37-42 devices in ~12 s | **1 device** (the phone itself) | a normal-looking result, **and it is saved to History** |
| mDNS browser | 4 services, no dialog | **a system "Choose a device to connect" picker** (`NsdPickerActivity`), **8 in a row**, one for each service type the app browses in parallel | declining all of them leaves "0 services" with the scan still running; the picker did list the printer |
| Wake-on-LAN to 255.255.255.255 | "Magic packet sent" | fails | raw `sendto failed: EPERM (Operation not permitted)` |
| Revoking during a LAN scan | n/a | n/a | Android kills the process ("permissions revoked", "app died, no saved state"). A scan revoked 4 s in still appeared in History as a normal 40-device scan. |

Not run: LAN throughput (no iperf3 server on the LAN; it is plain LAN TCP, so expect the
port-scan behaviour), widget refresh (needs a widget placed on the home screen), TLS CT,
and large screens. A forced `cmd jobscheduler run` of Device Watch did nothing:
WorkManager reschedules periodic work that isn't due yet. Watch was left on with the
permission denied, so the next hourly run is the denied background check.

What this means for the bump:
- The app must check the permission itself and show a "Local network access" state
  before LAN scan, port scan, ping and WoL run. Otherwise users get wrong answers that
  look valid: closed ports, a 1-device network, 100% loss.
- A scan with the permission denied must not be saved to History or the inventory, or
  it records most of the LAN as gone. The same applies to a scan cut short by a revoke.
- mDNS needs a single request for the permission before browsing. Browsing ~8 types in
  parallel without it gives the user a wall of system dialogs.

## Target-36 results (2026-12-24, same Pixel 8 Pro)

**The released app is affected now, before any target bump.** With a target-36 build that does not
declare the permission, Android 17 still adds `ACCESS_LOCAL_NETWORK` and grants it. Settings lists it
under **Nearby devices**, as "Allow to keep app working". After choosing **Don't allow** there:

- LAN Scan of the /24 found 1 device, the phone itself.
- Port Scanner showed 1 open port on the gateway and listed the rest as "Closed".
- Ping to the gateway failed with `sendmsg: Operation not permitted` (checked with `run-as`, permission
  revoked over adb).

"Allow to keep app working" was no longer offered afterwards; only "Allow" and "Don't allow" were.

**Do not declare the permission before the target bump.** Updating the installed app to the same build
with a `<uses-permission>` line for it switched the grant off (`granted=false`). The implicit grant
carries the flag `REVOKE_WHEN_REQUESTED`. So a build that declares it must also ask for it, and until
then the app can only detect the denial and point to Settings.

### What the app does about it

`LocalNetworkAccess` (`core:network`) asks Android whether access is off, and `LocalTargetAccess` decides
whether one target is affected. The tools then show `LocalNetworkBlockedNotice` instead of a result and
save nothing. The permission is neither declared nor requested.

Checked on the Pixel with access off, target 36:

- LAN Scan, Port Scanner, Ping, Traceroute, TLS Inspector and the latency monitor (all to the gateway),
  mDNS, Wake-on-LAN and LAN Throughput showed the notice. mDNS opened no system pickers, and LAN Scan
  left nothing in History.
- Ping, Traceroute and Measure hops to 1.1.1.1 worked. Measure hops left out the gateway and said why.
- A Network Watch check recorded `LOCAL_NETWORK_BLOCKED` and changed no devices or alerts.
- After following the notice to Settings and allowing access, it was gone and LAN Scan found 38 devices.

Still open: the widget's latency when it measures a local address, private carrier hops on mobile data,
hosts reached through a VPN, and a LAN device's public IPv6 address. For about 5 seconds after access is
allowed, a run can still fail without the notice.

## Device matrix still to run (target-37 build)

Needs a phone or emulator on Android 17 with a debug build where only `targetSdk`
is raised to 37 (do not merge that change).

| Check | Permission granted | Denied | Revoked mid-scan |
|---|---|---|---|
| LAN scan (sweep, ARP, mDNS, SSDP, NetBIOS) | | | |
| Port scan to a LAN host | | | |
| Ping and traceroute to the gateway | | | |
| Ping to a public host (expect unaffected) | | | |
| Wake-on-LAN broadcast | | | |
| LAN throughput (iperf3) | | | |
| Device Watch in background | | | |
| Widget refresh latency | | | |
| TLS inspector on a CT-less public cert | n/a | n/a | n/a |
| Tablet / desktop window: every top-level screen | n/a | n/a | n/a |

For each cell record the error the code sees (`EPERM`, timeout, empty result) and the
text the user sees. That evidence decides the reachability classifier ("host down"
against "blocked by permission"), which ships with the bump together with the
"Local network access" state card, as the proposal says.

### Building and running the matrix build

A target-37 FOSS debug build compiles (2026-12-22) with three uncommitted edits:
`compileSdk = 37` and `targetSdk = 37` in both convention plugins, plus
`<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />` in
`app/src/main/AndroidManifest.xml`. AGP 8.10.1 warns that compileSdk 37 is
unsupported but builds. `aapt2 dump badging` shows `targetSdkVersion:'37'` and the
permission. The package is `com.ventouxlabs.netlens.debug`, so it installs beside the
release app without touching its signing or data. Do not merge these edits.

The app never requests the permission at runtime yet, so set each column with adb:

```bash
adb install -r app-foss-debug.apk
adb shell pm grant  com.ventouxlabs.netlens.debug android.permission.ACCESS_LOCAL_NETWORK   # granted
adb shell pm revoke com.ventouxlabs.netlens.debug android.permission.ACCESS_LOCAL_NETWORK   # denied / mid-scan
```

If `pm grant` refuses it as not changeable, that already answers whether it is a
runtime permission. Record that too.
