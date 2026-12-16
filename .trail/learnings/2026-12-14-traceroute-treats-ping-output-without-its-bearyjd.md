---
title: Traceroute treats ping output without its PING header as a failure
author: Bearyjd
date: 2026-12-14
branch: fix/traceroute-findings
id: l-8b016b23
scope: repo
status: active
src: agent
touches:
  - feature/traceroute/src/main/kotlin/com/ventouxlabs/netlens/feature/traceroute/engine/TracerImpl.kt
  - feature/traceroute/src/main/kotlin/com/ventouxlabs/netlens/feature/traceroute/TracerouteViewModel.kt
---

Decided: TracerImpl fails the trace when ping's output has no line starting 'PING ', rather than matching ping's error text, because the unknown-host wording differs between iputils versions and an unsent probe otherwise reads as a timeout on every hop. Watch out: the final VPN check in TracerouteViewModel now includes a ping of up to 5 s, so the check and the History write share one NonCancellable block; a cancellable check there loses a finished run when the user leaves. FakeProbeInterceptionDetector.gate also holds routesThroughVpn, so a test with two overlapping runs must clear gate before completing the first one. Not run on a phone.
