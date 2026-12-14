---
title: "Traceroute takes ping's colon or reverse name as the hop address on Android ping output"
author: Bearyjd
date: 2026-12-14
branch: docs/later-candidate-spec
id: l-cca364f0
scope: repo
status: active
src: agent
touches:
  - "feature/traceroute/src/main/kotlin/com/ventouxlabs/netlens/feature/traceroute/engine/TracerImpl.kt#parseHopOutput"
---

Found by reading TracerImpl against AOSP iputils ping.c (android10 to 16): without -n it prints 'From 1.2.3.4: ...' or 'From name (1.2.3.4): ...', and FROM_REGEX/EXCEEDED_REGEX capture the colon or the name, so hop.ip never equals targetIp. Why it matters: FakeTracer hides it from ViewModel tests, and desktop iputils omits the colon on TTL-exceeded lines, so a host run does not reproduce that half. Not yet reproduced on a phone. Fix (not made): pass -n to ping and parse an address literal without the trailing colon.
