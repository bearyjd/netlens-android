---
title: "Ping checks for made-up VPN replies with ICMP too, not only the TCP detector"
author: Bearyjd
date: 2026-12-14
branch: fix/ping-vpn-false-reply
id: l-c272176e
scope: repo
status: active
src: agent
touches:
  - "feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/PingViewModel.kt#fakesPingReplies"
---

Decided: PingViewModel also pings the documentation addresses when the target goes into a VPN, because ProbeInterceptionDetector judges TCP handshakes while issue #236 reports made-up ICMP replies, and nobody has checked that RethinkDNS does both. Ruled out: treating the reported ~3 s latency or ttl=64 as the sign of a made-up reply, since a real slow reply looks the same. Watch out: neither check has been run against RethinkDNS, and the reporter has not yet answered what 1.7.0 shows, so do not call #236 solved.
