---
title: "The native iperf library is 64-bit only, so the screen must handle its absence"
author: Bearyjd
date: 2026-12-14
branch: feat/lan-throughput-history
cost: { minutes: 9, tokens: 86242 }
id: l-89476ae7
scope: repo
status: active
replaces: l-1fce6c4d
src: agent
touches:
  - app/build.gradle.kts
  - app/src/main/kotlin/com/ventouxlabs/netlens/navigation/DeepLinkRouter.kt
  - app/src/main/kotlin/com/ventouxlabs/netlens/navigation/NetLensNavHost.kt
  - app/src/main/kotlin/com/ventouxlabs/netlens/navigation/ToolDestination.kt
  - app/src/test/kotlin/com/ventouxlabs/netlens/navigation/DeepLinkRouterTest.kt
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/NativeIperf.kt
  - core/iperf/src/main/kotlin/com/ventouxlabs/netlens/core/iperf/ThroughputEngine.kt
  - core/iperf/src/test/kotlin/com/ventouxlabs/netlens/core/iperf/ThroughputEngineTest.kt
  - docs/CODEMAPS/architecture.md
  - docs/CODEMAPS/features.md
---

## Decided
`core:iperf` builds only arm64-v8a and x86_64. The app already ships 32-bit libraries from AndroidX, so it still installs on 32-bit phones, but there `libnetlensiperf.so` is missing and the first run would crash with UnsatisfiedLinkError. The engine loads the library defensively and reports Unsupported, and the screen shows a message and disables Start.

## Tried and ruled out
Adding 32-bit ABIs now: the checked-in iperf_config.h came from a 64-bit configure run and would need regenerating and verifying.
Reusing the existing debug build on a phone for device checks: it was signed with a different key than the local debug keystore, so install failed. Uninstalling would have wiped its data, and the release keystore was not ours to reuse for a test. A temporary applicationIdSuffix (".debug.iperfcheck", reverted after the build) installs beside it with no data loss.

## Watch out
Tapping Tailscale's toggle did not turn it off on the Fold. `am force-stop com.tailscale.ipn` tears the VPN down, but afterward the app sits at "Not connected": launching it is not enough, tap its Connect button (about 540,1581 on the Fold) to restore the VPN, and confirm with `dumpsys connectivity | grep -c "VPN CONNECTED"`.
Screenshots with `screencap -d` returned black for the display ids tried; the uiautomator dump was enough to read screen state. The home search field keeps its text after Back, and `input text` scrambles letters: clear it with MOVE_END plus DEL and type one character at a time with 0.5 s gaps.

In the code: core/iperf/.../ThroughputEngine.kt (isSupported, Unsupported), feature/lanthroughput; results in docs/superpowers/specs/2026-12-07-lan-throughput-feasibility.md.
