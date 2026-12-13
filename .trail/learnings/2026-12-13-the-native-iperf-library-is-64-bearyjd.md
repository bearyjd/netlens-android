---
title: "The native iperf library is 64-bit only, so the screen must handle its absence"
author: Bearyjd
date: 2026-12-13
branch: feat/lan-throughput-screen
cost: { minutes: 42, tokens: 233504 }
id: l-1fce6c4d
scope: repo
status: active
src: agent
touches:
  - core/iperf/build.gradle.kts
  - core/iperf/src/main/AndroidManifest.xml
  - core/iperf/src/main/cpp/CMakeLists.txt
  - core/iperf/src/main/cpp/bridge.c
  - core/iperf/src/main/cpp/iperf_config.h
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/ConnectivityLanNetworkSource.kt
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/LanTargetPolicy.kt
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/LanThroughputModels.kt
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/NativeIperf.kt
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/ThroughputEngine.kt
---

## Decided
`core:iperf` builds only arm64-v8a and x86_64. The app already ships 32-bit libraries from AndroidX, so it still installs on 32-bit phones, but there `libnetlensiperf.so` is missing and the first run would crash with UnsatisfiedLinkError. The engine now loads the library defensively and reports Unsupported, and the screen shows a message and disables Start.

## Tried and ruled out
Adding 32-bit ABIs now: the checked-in iperf_config.h came from a 64-bit configure run and would need regenerating and verifying.
Reusing the existing debug build on a phone for device checks: it was signed with a different key than the local debug keystore, so install failed. Uninstalling would have wiped its data, and the release keystore was not ours to reuse for a test. A temporary applicationIdSuffix (".debug.iperfcheck", reverted after the build) installs beside it with no data loss.

## Watch out
Turning Tailscale off by tapping its toggle did not work on the Fold; `am force-stop com.tailscale.ipn` tears the VPN down and launching the app brings it back.
Screenshots with `screencap -d` returned black for the display ids tried; the uiautomator dump was enough to read screen state.

In the code: core/iperf/.../ThroughputEngine.kt (isSupported, Unsupported), feature/lanthroughput; results in docs/superpowers/specs/2026-12-07-lan-throughput-feasibility.md.
