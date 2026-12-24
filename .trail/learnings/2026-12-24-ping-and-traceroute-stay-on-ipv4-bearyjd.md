---
title: Ping and Traceroute stay on IPv4 for a name unless it has only IPv6 addresses or the user chooses IPv6
author: Bearyjd
date: 2026-12-24
branch: feat/ipv6-traceroute
id: l-cd42318b
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - README.md
  - app/src/main/kotlin/com/ventouxlabs/netlens/ui/home/latency/LatencyMonitorViewModel.kt
  - app/src/test/kotlin/com/ventouxlabs/netlens/navigation/ShareRunTest.kt
  - app/src/test/kotlin/com/ventouxlabs/netlens/ui/home/latency/LatencyMonitorViewModelTest.kt
  - core/network-testing/src/main/kotlin/com/ventouxlabs/netlens/core/network/testing/TestLocalTargetAccess.kt
  - core/network/src/main/kotlin/com/ventouxlabs/netlens/core/network/LocalTargetAccess.kt
  - core/network/src/test/kotlin/com/ventouxlabs/netlens/core/network/LocalTargetAccessTest.kt
  - core/ui/build.gradle.kts
  - core/ui/src/main/res/values/strings.xml
---

## Decided
- Automatic keeps IPv4 whenever a name has an IPv4 address, so results people compare over time do not change when their network gains IPv6.
- One version is chosen per trace, not per probe, so a path never mixes the two.
- Choosing a version the name has no address for is refused with a message before the run. Running it would look like 100% loss.
- The choice is not stored in saved targets; opening one goes back to Automatic.

## Watch out
- Android leaves IPv6 addresses out of a lookup on a network without IPv6, so the message speaks of the name on this network.
- The lookup cannot be interrupted, so it is abandoned when the user taps Stop. Do not make the run wait for it.
- A multi-hop IPv6 route can be tested without public IPv6: on a rootable emulator image, three network namespaces joined by veth pairs, a policy rule for the test prefix, and a bind-mounted hosts file for test names. The next hop's own subnet must be in the same routing table as the route, or Android's rules make the gateway unreachable.

In the code: `IpVersion`, `pingProgram`, `lacksAddress`, `lookUpAddresses` in `core/network/.../IpVersion.kt`; `unshare -n`, `nsenter -t PID -n --`.
