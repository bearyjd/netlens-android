---
title: "Traceroute: ping can print its header and still not send"
author: Bearyjd
date: 2026-12-14
branch: fix/traceroute-findings
id: l-7d195ad8
scope: repo
status: active
replaces: l-8b016b23
src: agent
touches:
  - feature/traceroute/src/main/kotlin/com/ventouxlabs/netlens/feature/traceroute/engine/TracerImpl.kt
---

Decided: TracerImpl also fails the trace on a 'ping: sendmsg:' line, because iputils prints the PING header before it sends, so a probe refused at send time (Message too long reproduced on a Linux host) still has a header and read as a timeout on every hop. A failure after some hops keeps those hops on screen. Android's ping output was not tried on a phone.
