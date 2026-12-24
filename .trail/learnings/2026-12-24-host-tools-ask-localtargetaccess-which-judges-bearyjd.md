---
title: "Host tools ask LocalTargetAccess, which judges a name by its first address and lets VPN routes through"
author: Bearyjd
date: 2026-12-24
branch: feat/local-access-host-tools
id: l-b6d612ab
scope: repo
status: active
src: agent
touches:
  - feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/PingViewModel.kt
  - feature/traceroute/src/main/kotlin/com/ventouxlabs/netlens/feature/traceroute/TracerouteViewModel.kt
---

## Decided
LocalTargetAccess.isBlocked(host) wraps LocalNetworkAccess for tools whose target may be public. It judges a name by InetAddress.getByName, because a socket and ping given that name also go to its first address; asking whether any record is private would block a run that reaches a public one. A target that ProbeInterceptionDetector.routesThroughVpn reports, or one of the phone's own addresses, is not blocked: Android's documentation excludes VPN interfaces from local network protection. The VPN case comes from that documentation and was not measured on a phone.

## Tried and ruled out
Adding carrier-grade NAT and multicast to SsrfGuard.isBlockedAddress: that would also change what HTTP Tester, Endpoint Monitor and WHOIS refuse. isLocalNetworkAddress adds them on top instead.

## Watch out
PingViewModel must decide before ContinuousPingService starts, because stopping the service before it posts its notification makes Android end the app. TracerouteViewModel.measureHops pings the private hops of a public route directly, so a blocked phone would report loss there; those hops are left out of the round.
