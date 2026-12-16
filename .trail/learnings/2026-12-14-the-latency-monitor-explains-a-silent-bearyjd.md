---
title: "The latency monitor explains a silent ping exit itself, not through PingerImpl"
author: Bearyjd
date: 2026-12-14
branch: fix/latency-monitor-findings
id: l-629ed2f6
scope: repo
status: active
src: agent
touches:
  - "app/src/main/kotlin/com/ventouxlabs/netlens/ui/home/latency/LatencyMonitorViewModel.kt#LatencyMonitorViewModel"
  - "feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/engine/PingerImpl.kt#PingerImpl"
---

LatencyMonitorViewModel treats a continuous ping that completes with no echo reply as failed, because ping -i 1 has no packet count and only ends by itself when it gave up (unresolvable name, unreachable network). PingerImpl was left completing normally on purpose: Ping's fixed run exits non-zero for a run of plain timeouts and its ViewModel relies on a normal completion to fill those rows, so throwing on exit status would turn lost packets into an error. Exit status alone therefore cannot separate the two without knowing the mode.
