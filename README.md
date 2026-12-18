# NetLens

A comprehensive Android network diagnostics toolkit. Inspect, diagnose, and monitor your network from a single app — no ads, no tracking, open source under AGPL-3.0. The FOSS build has every feature unlocked; the Google Play build sells an optional Pro tier.

[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" alt="Get it on Google Play" height="80">](https://play.google.com/store/apps/details?id=com.ventouxlabs.netlens)

Install NetLens from Google Play or [F-Droid](https://f-droid.org/packages/com.ventouxlabs.netlens/).
[GitHub Releases](https://github.com/bearyjd/netlens-android/releases) also publishes the FOSS APK
(`app-foss-release.apk`). Use one distribution source: Play App Signing uses a different key.
Versions can reach stores at different times; check the listing you install from.

See the [changelog](CHANGELOG.md) for shipped releases and the
[roadmap](docs/backlog/competitive-feature-roadmap.md) for work in development.

## Features

### Network Info
- **IP Info** — Public IP address and geolocation lookup (IPinfo API)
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
Lookups use the current DNS resolver setting. Saved queries survive automatic
History cleanup and **Clear All**.

### Saved TLS targets (unreleased)

After a successful inspection, choose **Save TLS target** in the toolbar. Open one from
**Saved TLS targets** to fill in the host and port, then tap **Inspect**. Saved targets survive
automatic History cleanup and **Clear All**.

### Saved Traceroute targets (unreleased)

After a trace finishes, choose **Save Traceroute target** in the toolbar. Open one from
**Saved Traceroute targets** to fill in the host, then tap **Trace**. Saved targets survive
automatic History cleanup and **Clear All**.

### New in development

These features are in the working tree and are not part of v1.7.0:

- **LAN Scan:** swipe or tap the suggested subnet to fill it and start a scan. Use **Saved → Compare**
  to compare two snapshots when NetLens has matching network evidence.
- **Devices:** open **Alert history** to review recent detections, including when Android notifications are off.
- **Connection Diagnosis:** opens with a plain-language verdict (for example "Android has not
  confirmed internet access" or "Name lookup (DNS) failed") and next-step buttons that open Ping, DNS
  Lookup, Traceroute, TLS Inspector or VPN Status with the test host filled in. **Show details** has the
  raw values. The check runs when the screen opens and sends no traffic; the optional DNS and TLS test
  to the disclosed endpoint stays behind its own button. Preview a report without Wi-Fi names or IP
  addresses.
- **Permissions:** Wi-Fi Analyzer, Cell Tower, LAN Scan (**Use my location**) and Devices alerts ask
  when you use the feature. If you have blocked a permission, the screen says so and offers **Open
  settings**.
- **Host suggestions:** chips under the host field offer the last host and your saved targets in Ping,
  DNS Lookup, Traceroute and TLS Inspector, and your router (on Wi-Fi or Ethernet) in Ping and
  Traceroute. A saved TLS target also fills its port. A chip only fills the field; nothing runs until
  you start the tool.
- **WiFi Analyzer:** use **Coverage → Compare surveys** to compare signal at uniquely named spots.
  Saved captures can show different serving access points without claiming continuous roam tracking.

## Building

### Requirements

- JDK 17
- Android SDK with compileSdk 35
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
