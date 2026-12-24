---
title: "Local network block in mDNS, Wake-on-LAN and LAN Throughput"
author: Bearyjd
date: 2026-12-24
branch: feat/local-access-lan-tools
id: l-9b4630ca
scope: repo
status: active
src: agent
touches:
  - feature/mdns/src/main/kotlin/com/ventouxlabs/netlens/feature/mdns/MdnsViewModel.kt
  - feature/wol/src/main/kotlin/com/ventouxlabs/netlens/feature/wol/WolViewModel.kt
---

## Decided
- MdnsViewModel.startScan asks LocalNetworkAccess before collecting any discoverServices flow: on a blocked Android 17 phone each NsdManager discovery opens a system device picker, one per service type.
- WolViewModel.sendWol blocks every destination while denied, a public address too, so one notice explains the tool. A public address would still be reachable.
- The three screens put LocalNetworkBlockedNotice above the scrolling content, not inside it, because Send and Start can be far down the list or form.
