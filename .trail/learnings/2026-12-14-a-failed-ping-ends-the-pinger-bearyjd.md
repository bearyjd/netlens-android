---
title: A failed ping ends the Pinger flow normally
author: Bearyjd
date: 2026-12-14
branch: fix/host-input-findings
id: l-8b73b7d2
scope: repo
status: active
src: agent
touches:
  - "feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/engine/PingerImpl.kt#PingerImpl"
  - "app/src/main/kotlin/com/ventouxlabs/netlens/ui/home/latency/LatencyMonitorViewModel.kt#LatencyMonitorViewModel"
---

PingerImpl.runPingProcess sends only lines PingOutputParser.parseReplyLine recognises, never reads the exit status and closes the channel without a cause. An unresolvable name or an unreachable network therefore completes the flow with no result and no exception: a collector's catch does not run, so LatencyMonitorViewModel leaves state.error null. Only a refused host or a ping that cannot be started reaches catch. Do not claim in the UI or CHANGELOG that a failed ping is explained unless completion without a reply is handled, because catch alone never sees it.
