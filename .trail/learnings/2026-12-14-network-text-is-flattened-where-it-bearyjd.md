---
title: "Network text is flattened where it enters state, and multi-line bodies use flattenLines"
author: Bearyjd
date: 2026-12-14
branch: fix/hostile-text-audit
id: l-c14f3314
scope: repo
status: active
src: agent
touches:
  - "core/network/src/main/kotlin/com/ventouxlabs/netlens/core/network/DisplayText.kt#DisplayText"
  - "feature/mdns/src/main/kotlin/com/ventouxlabs/netlens/feature/mdns/model/MdnsService.kt#MdnsService"
---

## Decided
Flatten network text once, in the ViewModel or engine that first puts it in state, so screen, copy, share and History get the same value. WHOIS raw records and HTTP bodies use DisplayText.flattenLines, which keeps line breaks and tabs and has no whole-string combining mark cap (32 would cut real Thai or Vietnamese pages). History, Network Log and Monitor also flatten on read, because older rows hold raw text.

## Tried and ruled out
Flattening in each Composable: share text and History then miss it, and most feature modules have no Compose test. Using the flattened mDNS name as the list key: two names that differ only in invisible characters collapse to one key and LazyColumn throws, so MdnsService.id keeps the advertised identity through copy.
