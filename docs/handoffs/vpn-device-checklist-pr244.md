# Device checklist: PR #244 (VPN probe interception, follow-up to #241 / #236)

Branch `fix/vpn-probe-followups`, written at `b3d96acb`. Expected results are read from the code, not observed:
nothing here has run on a device. How a given VPN app routes and answers is an assumption to confirm (section 2).
A result that differs is a finding; record it, do not adjust the expectation to fit.

## 1. Build and install

```bash
cd /home/user/workspace/netlens-android
export JAVA_HOME=/home/user/toolchain/jdk ANDROID_HOME=/home/user/toolchain/sdk
ADB=/home/user/toolchain/sdk/platform-tools/adb
APKSIGNER=/home/user/toolchain/sdk/build-tools/36.0.0/apksigner
$ADB devices -l
S=<serial>
```

### 1a. Debug build (everything except the widget)

Installs as `com.ventouxlabs.netlens.debug`, beside the release app. FOSS is always Pro.

```bash
./gradlew assembleFossDebug -Dorg.gradle.jvmargs="-Xmx6g -Dfile.encoding=UTF-8"
$ADB -s $S install -r app/build/outputs/apk/foss/debug/app-foss-debug.apk
```

Per-app VPN exclusions must name the debug package while testing it.

### 1b. Release build (widget, and a short R8 smoke test)

This **replaces the installed release app**. Never uninstall it (that wipes the Room database), never use `-d`.
Signing needs `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`
(or `release.*` in `local.properties`). Without them the output is `*-unsigned.apk`: stop there.
Pick the flavor already on the phone (`foss` below; use `gplay` / `Gplay` if that is what is installed).

```bash
./gradlew assembleFossRelease -Dorg.gradle.jvmargs="-Xmx6g -Dfile.encoding=UTF-8"
NEW=app/build/outputs/apk/foss/release/app-foss-release.apk

# Compare signer and version before installing. Install only if the digests are identical.
TMP=$(mktemp -d)
P=$($ADB -s $S shell pm path com.ventouxlabs.netlens | tr -d '\r' | grep '/base.apk$' | sed 's/^package://')
$ADB -s $S pull "$P" "$TMP/installed.apk"
digest() { $APKSIGNER verify --print-certs "$1" | grep -m1 'certificate SHA-256' | awk '{print $NF}'; }
OLD_D=$(digest "$TMP/installed.apk"); NEW_D=$(digest "$NEW")
echo "installed=$OLD_D"; echo "new=$NEW_D"
$ADB -s $S shell dumpsys package com.ventouxlabs.netlens | grep -E 'versionCode|versionName|installerPackageName'
[ -n "$OLD_D" ] && [ "$OLD_D" = "$NEW_D" ] && $ADB -s $S install -r "$NEW" || echo "NOT INSTALLED"
```

- Digests differ (for example a Play-signed install) or the installed `versionCode` is above 26: do not install.
  Use another phone or one without the release app.
- If no release app is installed, `pm path` is empty: there is nothing to overwrite, so
  `$ADB -s $S install "$NEW"` is safe.
- The branch carries `master`'s unreleased changes too. There is no Room schema change since v1.6.0.
- Speed Test rows saved without latency store -1; an older build shows them as "-1 ms".

## 2. VPN configurations and preflight

| Id | Configuration |
|----|---------------|
| V0 | No VPN (control) |
| R1 | RethinkDNS on, **Do not route Private IPs** OFF |
| R2 | RethinkDNS on, **Do not route Private IPs** ON |
| R0 | RethinkDNS installed but turned off, straight after R1/R2 |
| TS | Tailscale split tunnel: no exit node, no accepted subnet route covering the test LAN |
| FT | Normal full-tunnel VPN that really forwards (routes `0.0.0.0/0`) |

Fill in once: phone, Android version, VPN app versions. On Android 10 to 12 a blocking-only route cannot be told
from a carrying one.

For each VPN configuration record:

```bash
$ADB -s $S shell dumpsys connectivity | grep -E 'VPN|Routes|Bypass'
```

- Are the LAN range, public addresses, `198.51.100.254`, `203.0.113.254` (and for IPv6 `2001:db8::/32`) routed into the VPN?
- Does the VPN allow apps to bypass it? Is "Block connections without VPN" (lockdown) on?

These decide the outcome:

- **Intercepted** = unbound target routed into a VPN, AND both test addresses routed into it, AND it completes
  TCP handshakes with them (port 7, 750 ms). Loopback and the phone's own addresses never count.
- **Bound** = LAN Scan and host port scan managed to bind to Wi-Fi/Ethernet. Then they do not ask the detector.
  Whether binding succeeds depends on the VPN's bypass setting. Test both settings if the app has one.

Expected per configuration:

| | Public target | LAN target |
|---|---|---|
| V0, R0 | normal | normal |
| R1 | intercepted | intercepted (when unbound) |
| R2 | intercepted, if the test addresses stay routed | normal (LAN not routed) |
| TS | normal | normal |
| FT | normal | normal values, but carried by the VPN unless excluded |

If R2 excludes the documentation ranges, or Rethink does not answer the handshake, "intercepted" will not occur:
that is the documented limit, so record the routes. Confirm Rethink really fakes replies by pinging an unused
address with another app.

Test targets: `PUB=1.1.1.1`, `LAN=` a real host with a known open port, `DEAD=` an unused LAN address.

## 3. Tool rows

Mark each cell pass / fail / n.a. Force-stop the app between configurations.

### LAN Scan (automatic range)

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| L1 | V0, R0 | Scan. | Real devices only; filed under the local network. | |
| L2 | R1, bypass allowed | Scan. | Binds: same device set as V0, not every address. Filed under the local network. | |
| L3 | R1, bypass not allowed / lockdown | Scan. | "Not scanned. The active VPN answers network probes itself..." No devices, nothing added to History or Devices. | |
| L4 | R2 | Scan. | Real results as V0, bound or not (LAN not routed). | |
| L5 | TS | Scan. | Real LAN results, not the Tailscale range; filed under the local network. | |
| L6 | FT, bypass allowed or LAN excluded | Scan. | Real LAN results, filed under the local network. | |
| L7 | FT, no bypass, LAN routed into VPN | Scan. | Runs (not blocked). Results are whatever the far side answers and are **not** filed under the local network. If empty: "No Wi-Fi or Ethernet connection was available..." | |
| L8 | R1, Wi-Fi off (mobile data) | Scan a typed private range. | Cannot bind: blocked notice if intercepted. | |
| L9 | R1 and FT | Tap the VPN's own range chip, if shown. | Never filed under the local network. Record whether it is blocked or runs. | |

### Host port scan (LAN Scan, tap a host, scan ports)

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| H1 | V0, TS, R2, FT with bypass | Scan ports on `LAN`. | Real open ports only. | |
| H2 | R1, bypass allowed | Same. | Binds: real open ports, matching V0. | |
| H3 | R1, no bypass (host list left from a V0 scan) | Same. | "Ports not scanned. The active VPN answers connections itself..." with **Try again**. No ports listed. | |
| H4 | From H3 | Turn the VPN off, tap **Try again**. | Scan runs with real results; notice gone. | |
| H5 | R1, bypass allowed | Start a host port scan, then start a LAN Scan while it still runs (if the UI allows). | Neither one loses the binding midway: no run of all-open ports or all-alive hosts. | |
| H6 | R1, bypass allowed | After H2 finishes, run Ping to `PUB`. | Ping warns: the app is no longer bound. | |
| H7 | R1 | Cancel a host port scan midway, then repeat H6. | Same as H6. | |

### Port Scan tool (does not bind)

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| P1 | V0, R0, TS, FT | Scan `PUB` and `LAN`. | Real open/closed results; saved to History. | |
| P2 | R1 | Scan `PUB` and `LAN`. | "Not scanned. The active VPN answers connections itself..." No rows, nothing in History. | |
| P3 | R2 | Scan `PUB`, then `LAN`. | `PUB` blocked as P2; `LAN` scans normally and is saved. | |
| P4 | R1 | Scan `127.0.0.1`. | Runs (never reported as intercepted). | |
| P5 | TS | Scan a Tailscale peer. | Runs normally (test addresses not routed). | |

### Ping (does not bind)

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| G1 | V0, R0, TS, FT | Fixed run to `PUB`, `LAN`, `DEAD`. | No VPN warning; saved to History; `DEAD` shows loss (FT: depends on the far side). | |
| G2 | R1 | Fixed run to `DEAD` and `PUB`. | Warning "...replies may be fake... This run is not saved to History." Not in History. | |
| G3 | R1 | Copy and share the G2 result. | Text includes "Warning: a VPN answered probes itself during this run..." | |
| G4 | R2 | Run to `PUB`, then `LAN`. | `PUB` as G2; `LAN` as G1. | |
| G5 | R1 | Continuous run, background the app. | Notification reads "Replies may be fake: a VPN answered probes (N sent)", no loss figure. Stop leaves no notification and no History row. | |
| G6 | Off to R1 | Start continuous, turn Rethink on, wait 35 s. | Warning appears within about 30 s; run not saved. | |
| G7 | R1 to off | Start continuous under R1, turn it off, wait 35 s, stop. | "A VPN answered network probes itself earlier in this run..."; export keeps the warning; not saved. | |
| G8 | Off to R1 | Start continuous, turn Rethink on, stop within 30 s. | End-of-run check flags it; not saved. | |
| G9 | R1 | Finish a run, then at once start another or open a saved target. | The first is still not saved; no stale warning on a newly opened target. | |

### Traceroute

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| T1 | V0, R0, TS, FT | Trace `PUB`. | Normal hops (or the same silence as the tool gives without this PR); geolocation; saved if any hop. | |
| T2 | R1, R2 | Trace `PUB`. | "No trace results. The active VPN answers network probes itself..." No hops, not saved. | |
| T3 | R2 | Trace `LAN`. | Normal trace. | |
| T4 | Off to R1 | Turn Rethink on during a long trace. | When it completes, hops are cleared, notice shown, not saved. | |

### Home latency monitor (default host 1.1.1.1)

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| M1 | V0, R0, TS, FT | Open Home with the monitor running. | Chart and values; no notice. | |
| M2 | R1, R2 | Open Home. | "Latency unavailable. The active VPN answers..." No chart or summary, no value flashes first. | |
| M3 | Off to R1 | Stay on Home, turn Rethink on, wait 35 s. | Within about 30 s data is cleared and the notice shows. Fabricated points before that are a known limit. | |
| M4 | R1 to off | Stay on Home, wait 35 s. | Notice goes; fresh points appear. | |
| M5 | R2, host set to `LAN` | Open Home. | Normal values. | |

### Speed Test (uses data)

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| S1 | V0, R0, TS, FT | Run. | Latency, download, upload; History row shows ms. | |
| S2 | R1, R2 | Run. | Latency shows a dash plus "Latency not measured..."; download and upload still measured. | |
| S3 | After S2 | Open History list and detail; copy the result. | List omits latency; detail "Not measured"; export "Latency: unavailable (a VPN answers connections itself)". Never "-1". | |

### Background watch (does not bind)

Setup: on Wi-Fi with no VPN, Devices screen: watch this network, master switch on, cadence 15 min. Then switch
configuration and wait for a due run (WorkManager may be late; a forced job run may be ignored before the period
has elapsed). Note the devices' last-seen times and notifications before and after.

| # | Config | Expected | Result |
|---|--------|----------|--------|
| W1 | V0, R0 | Sweep records real devices; no skip notice. | |
| W2 | R1 | Nothing recorded, no new-device alerts. Devices screen: "The last background check was skipped because the active VPN..." | |
| W3 | R2 | Sweep records normally; notice cleared. | |
| W4 | TS | Sweeps normally. | |
| W5 | FT, LAN routed into VPN | Skipped with notice, **even with bypass allowed** (deliberate, see PR). | |
| W6 | FT, LAN excluded | Sweeps normally. | |
| W7 | After W2 | Master switch off, or watch disabled: notice hidden. | |
| W8 | After W2, VPN off | Next successful sweep removes the notice. | |
| W9 | Off to R1 during a sweep (best effort) | Nothing from that sweep recorded; notice shown. | |

## 4. Widget (release build from 1b only)

`verify_widget.py` matches package `com.ventouxlabs.netlens` exactly, so it cannot check the debug build.
No layout changed in this PR. Latency text is shown by the Standard widget; place it, and the 4x2 as well.
Keep the home page with the widget on screen. The script calls bare `adb`.

```bash
export PATH=/home/user/toolchain/sdk/platform-tools:$PATH
python3 tools/verify_widget.py $S Standard
python3 tools/verify_widget.py $S FourByTwo
```

Exit 0 pass, 1 fail, 2 widget not found. The script assumes density 2.4375; pass `--density <dpi/160>` from
`adb shell wm density` if different. Read `docs/handoffs/widget-4x2-device-forensics-2026-09-13.md` first.

| # | Config | Steps | Expected | Result |
|---|--------|-------|----------|--------|
| D1 | V0, TS, FT | Refresh the widget (or wait for the 30 min run). | Standard shows "N ms". Script passes. | |
| D2 | R1, R2 | Refresh. | Standard shows "— ms"; the rest of the widget still updates. Script passes. No new latency sample. | |
| D3 | R0 after D2 | Refresh. | "N ms" returns. | |
| D4 | Airplane mode | Refresh. | "— ms", no crash. | |

D1 also covers the worker's new Hilt entry point under R8: if the widget stops updating, check
`$ADB -s $S logcat` for a crash.

## 5. Release-build smoke (optional, after 1b)

Under V0 and R1, repeat L1/L3, P2, G2 and S2 on the release build.

## 6. Known limits (do not file as new bugs)

- A VPN that fakes the target but does not route the reserved test ranges is not detected.
- LAN and port scans check only at the start; a VPN switched on partway is missed.
- Android 10 to 12: a blocking-only route reads as carrying.
- The latency monitor can show fabricated values for up to 30 s after a VPN turns on.
- The host port scan holds the Wi-Fi binding up to about 20 s when ports do not answer; other app traffic in that
  window can leave a bypassable VPN.
