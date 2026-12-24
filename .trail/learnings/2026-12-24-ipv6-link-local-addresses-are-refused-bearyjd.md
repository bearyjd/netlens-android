---
title: "IPv6 link-local addresses are refused instead of run, and Ping uses a second program for IPv6"
author: Bearyjd
date: 2026-12-24
branch: feat/ipv6-targets
id: l-8f9a39af
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - app/src/main/res/values/strings.xml
  - app/src/test/kotlin/com/ventouxlabs/netlens/navigation/ShareRunTest.kt
  - core/scan/src/main/kotlin/com/ventouxlabs/netlens/core/scan/engine/PortScannerImpl.kt
  - core/scan/src/test/kotlin/com/ventouxlabs/netlens/core/scan/engine/PortScannerImplTest.kt
  - feature/history/src/main/kotlin/com/ventouxlabs/netlens/feature/history/HistoryDetailSheet.kt
  - feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/engine/PingOutputParser.kt
  - feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/engine/PingerImpl.kt
  - feature/ping/src/main/res/values/strings.xml
  - feature/ping/src/test/kotlin/com/ventouxlabs/netlens/feature/ping/engine/PingOutputParserTest.kt
---

## Decided
- An IPv6 address is pinged with Android's separate IPv6 ping program. Names stay on the IPv4 one, so results people already know do not change.
- Addresses that start with fe80 are refused with a message saying so. They only work together with a network interface, and the app drops that part wherever it cleans a host, so a run would report a live device as down.
- One shared check decides which IPv6 addresses a tool can take.

## Tried and ruled out
- Asking the normal ping program for IPv6: on Android 17 it has no such option and calls an IPv6 address an unknown host.

## Watch out
- An IPv4 address written in IPv6 form is refused too, because the IPv6 program cannot send to it.
- The home network has no public IPv6. The emulator's built-in network answers IPv6 pings at fec0::2 and carries TCP to local IPv6 addresses, which is enough to test without a phone.

In the code: `isIpv6Target` and `parseIpLiteral` in `core/network/.../IpLiteral.kt`; `pingProgram` in `PingerImpl.kt`; `/system/bin/ping6`.
