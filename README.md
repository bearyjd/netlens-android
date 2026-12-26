# NetLens

A comprehensive Android network diagnostics toolkit. Inspect, diagnose, and monitor your network from a single app — no ads, no tracking, open source under AGPL-3.0. The FOSS build has every feature unlocked; the Google Play build sells an optional Pro tier.

[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80">](https://play.google.com/store/apps/details?id=com.ventouxlabs.netlens)

See the [NetLens website](https://bearyjd.github.io/netlens-android/) for an overview. Install NetLens from Google Play or [F-Droid](https://f-droid.org/packages/com.ventouxlabs.netlens/).
[GitHub Releases](https://github.com/bearyjd/netlens-android/releases) also publishes the FOSS APK
(`app-foss-release.apk`). Use one distribution source: Play App Signing uses a different key.
Versions can reach stores at different times; check the listing you install from.

See the [changelog](CHANGELOG.md) for shipped releases and the
[roadmap](docs/backlog/competitive-feature-roadmap.md) for work in development.

## Features

### Network Info
- **IP Info** — Public IPv4 and IPv6 address and geolocation lookup (IPinfo API)
- **WHOIS** — Domain and IP ownership information with reverse DNS
- **Cell Tower** — Serving cell metrics, neighboring cells, and signal strength
- **Security Posture** — Aggregate network security score with factor breakdown

### Connectivity
- **Ping** — Latency and reachability testing with continuous mode and saved targets
- **DNS Lookup** — Query A, AAAA, MX, TXT, and other DNS record types, and save named queries
- **Traceroute** — Trace the network path with hop geolocation visualization
- **Speed Test** — Measure download/upload speed and latency with sparkline history

### Discovery
- **LAN Scan** — Discover devices on your local network with MAC vendor lookup and save snapshots
- **Devices** — Persistent device inventory with custom names and Pro background watch that alerts when a new device joins a watched network
- **mDNS Browser** — Find Bonjour / .local services on the network
- **Port Scanner** — Scan for open TCP ports with risk severity badges
- **Wi-Fi Analyzer** — View nearby networks and channel usage, or record named signal measurements under Coverage

### Security & Web
- **Wi-Fi Audit** — Security audit on join with WPS / weak-cipher detection
- **VPN Status** — Tunnel state and leak check
- **DNS Leak Test** — Detect DNS queries escaping the configured resolver
- **TLS Inspector** — Inspect SSL/TLS certificates and cipher suites
- **HTTP Tester** — Send custom HTTP requests and inspect responses

### Tools
- **IP Calculator** — Subnet calculator with CIDR notation, host ranges, and network class
- **Wake-on-LAN** — Send magic packets to wake network devices
- **Endpoint Monitor** — Track uptime and latency of HTTP endpoints
- **Network Change Log** — Timeline of connectivity changes (Wi-Fi/cellular up/down, capabilities); not per-app traffic capture
- **History** — Browse past scan results with search and filtering
- **Home Screen Widget** — Configurable Glance widget (4×1 / 4×2) with refresh and quick-launch chips

> NetLens does not capture packets or log per-app traffic; for that, see [PCAPdroid](https://github.com/emanuele-f/PCAPdroid).

### Saved Ping targets

After a Ping run, use **Save Ping target** in the toolbar and give the target a name.
Open **Saved Ping targets** in the same toolbar to restore the host and continuous
mode or fixed packet count. Tap **Ping** when you are ready to rerun it.
You can remove a target from that list. Targets are kept separately from History
and survive both automatic history cleanup and **Clear All**.

### Saved DNS queries

After a lookup, choose **Save DNS query** in the toolbar. Open a query from **Saved
DNS queries** to restore its domain and record types, then tap **Lookup** to run it.
Lookups use the current DNS resolver setting: an IP address, an `https://` address for
DNS over HTTPS, a `tls://` address for DNS over TLS, or a `quic://` name for DNS over QUIC.
Saved queries survive automatic History cleanup and **Clear All**.

### New in v1.10.0

- **DNS over HTTPS, TLS and QUIC:** set an `https://`, `tls://` or `quic://` address under Settings →
  DNS resolver, and DNS Lookup asks only that server.
- **IPv6** addresses work in Ping, the latency monitor, Traceroute, Port Scanner and TLS Inspector. Ping
  and Traceroute let you choose IPv4 or IPv6 for a name, and IP Info shows your public IPv6 address.
- **Copy and share (Pro)** in Security Posture, Wi-Fi Audit and Endpoint Monitor.

See the [changelog](CHANGELOG.md) for the full list. IPv6 has not been tried over a public IPv6
connection yet.

### New in v1.9.0

- **Android 17:** if Nearby devices is turned off for NetLens in Android settings, Android blocks it from
  your local network. The LAN tools now say so and show how to allow it, instead of missing devices or
  showing open ports as closed.
- **Wake-on-LAN:** saved targets show their broadcast address and port, and both can be edited.
- **Wi-Fi Analyzer** includes 5 GHz channels 169, 173 and 177 and draws wide networks over the channels
  they use.

See the [changelog](CHANGELOG.md) for the full list.

### New in v1.8.0

See the [changelog](CHANGELOG.md) for the full list, including what has not been tried on a phone yet.
Stores can offer a new version at different times.

**Start faster**

- **Home** can suggest a first step: Connection Diagnosis when there is no network, or LAN Scan on
  Wi-Fi or Ethernet with no scan in History. Tapping the row only opens the tool.
- **App shortcuts:** long-press the NetLens icon to open Diagnosis, Ping, LAN Scan or Speed Test.
- **Check connection tile:** a Quick Settings tile that shows Android's own network status without
  sending traffic. Add it from Connection Diagnosis on Android 13 or later, or from the Quick Settings
  editor.
- **Send to NetLens:** share a host or web address from another app, edit the host, and choose a
  diagnostic. Only the host and an explicit port are kept, and nothing starts until you tap **Run**.
- **Host suggestions:** chips under the host field in Ping, DNS Lookup, Traceroute and TLS Inspector
  offer the last host and your saved targets, and your router in Ping and Traceroute. **Paste** reads
  the clipboard only when you tap it. A chip only fills the field.
- **IPv4 or IPv6:** Ping and Traceroute use a name's IPv4 address when it has one. Choose **IPv6** under
  the host field to use its IPv6 address. The choice is not kept in saved targets.
- **Saved Traceroute and TLS targets:** save from the toolbar after a finished run. **Open** fills the
  form and **Open and run** starts it. They survive History cleanup and **Clear All**, like Ping
  targets and DNS queries.
- **Permissions** are asked for when you use the feature that needs them. If you have blocked one,
  the screen says so and offers **Open settings**.

**Connection Diagnosis**

Opens with a plain-language verdict (for example "Android has not confirmed internet access") and
buttons that open the next tool with the test host filled in. It runs when the screen opens and sends no
traffic. The optional DNS and TLS test to `www.google.com:443` runs only from its own button. Preview,
copy or share (Pro) a report as text or CSV, or a summary with your latest saved Ping, DNS, TLS and
Traceroute statistics. The reports leave out Wi-Fi names and IP addresses.

**LAN Throughput**

Measure TCP upload or download speed to an iPerf3 server you run on your own Wi-Fi network. Enter its
private IPv4 address; the test is refused while a VPN is the default network. 64-bit devices only.

**LAN Scan and Devices**

- Swipe or tap the suggested subnet to fill it and start a scan.
- **Saved → Compare** compares two snapshots of a network, and a summary shows what changed between the
  latest two saved scans of the same verified network.
- **Alert history** lists recent detections, including when Android notifications are off.
- **Watch** (Pro) also works on phones that hide the router's hardware address, if the router has a
  self-signed certificate NetLens can recognise. It says when it last checked, treats the first sweep as a quiet baseline, and sends one
  notification per scan.
- **Check ports** and **Wake** on a saved device open Port Scanner or Wake-on-LAN filled in. Nothing is
  scanned or sent until you start it there.

**Wi-Fi Analyzer**

- A channel crowding card (Pro) rates each 20 MHz channel in the selected band from the networks your
  phone could hear. It does not measure traffic or predict speed.
- The network list shows when its results were captured and whether a refresh failed.
- **Coverage → Compare surveys** compares signal at uniquely named spots. Preview networks as CSV or a
  survey comparison as text or CSV; sharing needs Pro.

**Results you can read more from**

- **Ping:** pause and resume a continuous run, and see which kind of missing reply it was.
- **Traceroute:** **Measure hops** adds loss and timing per hop, and lists other addresses that answer
  there.
- **DNS Lookup:** what the server replied for each record type; **Show details** has flags and authority
  records.
- **TLS Inspector:** warns when the certificate is not for the name you entered.
- **History:** **Re-run** opens the tool and, where it takes one, fills in the saved host, address or URL.
  Ping, Traceroute, DNS Lookup and TLS Inspector then start by themselves; the others wait for you.

## Building

### Requirements

- JDK 17
- Android SDK with compileSdk 35, NDK 27.1.12297006 and CMake 3.22.1
- A network connection on the first build, to download the iPerf3 source used by LAN Throughput
- Android Studio Ladybug or later (recommended)

### Build

```bash
# FOSS debug APK (no billing, Pro always on)
./gradlew assembleFossDebug

# Google Play debug APK (with billing)
./gradlew assembleGplayDebug

# Run all unit tests
./gradlew testFossDebugUnitTest testGplayDebugUnitTest testDebugUnitTest

# Run tests for a specific module
./gradlew :feature:ping:testDebugUnitTest
```

### Release Signing

Create a keystore and add these properties to `local.properties`:

```properties
release.storeFile=path/to/release.keystore
release.storePassword=your-store-password
release.keyAlias=your-key-alias
release.keyPassword=your-key-password
```

Or set equivalent environment variables for CI: `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`.

```bash
./gradlew assembleRelease
```

## Architecture

Multi-module Gradle project with convention plugins:

```
app                  — Single Activity, navigation host, theme
feature/*            — Self-contained feature modules
core/network         — Connectivity monitoring, SSRF guard, result export
core/data            — Room database, DAOs, Hilt data module
core/scan            — LAN scan engines + device-inventory repository (shared by lanscan & devices)
core/billing         — ProStatus interface (FOSS / Google Play flavors)
core/ui              — Shared UI: tokens (status colors, spacing), permission gate, host suggestions, result actions
core/oui             — MAC address vendor lookup
core/iperf           — Native iPerf3 engine for LAN Throughput
widget               — Glance home screen widget
build-logic/         — Convention plugins (Android, Compose, Hilt)
```

See the [feature module index](docs/CODEMAPS/features.md) and [architecture map](docs/CODEMAPS/architecture.md).

**Stack**: Jetpack Compose, Material 3, Hilt, Room, Ktor (CIO), Navigation Compose, Glance, dnsjava, kotlinx-serialization.

## Privacy

NetLens has no accounts, analytics, ads, or tracking, and the developer collects no data. Some tools
contact third-party services directly. See the [privacy policy](docs/PRIVACY_POLICY.md) for the
destinations, when they're contacted, and what is stored on your device.

## How this was built

Most of NetLens's code was written with AI assistance (Claude Code), directed and reviewed by the maintainer and checked on a real device. The repository's agent instructions are in [CLAUDE.md](CLAUDE.md) and [AGENTS.md](AGENTS.md); tests and CI run on every change. Treat it as a young project, and open an issue if something is wrong.

## License

Copyright (C) 2026 Ventoux Advisory Co

This program is free software: you can redistribute it and/or modify it under the terms of the GNU Affero General Public License as published by the Free Software Foundation, version 3.

See [LICENSE](LICENSE) for the full text.
