---
title: "L1 result words: why most lookalike states do not take a shared word"
author: Bearyjd
date: 2026-12-22
branch: feat/result-vocabulary
id: l-43965b51
scope: repo
status: active
src: agent
touches:
  - core/ui/src/main/res/values/strings.xml
  - feature/dnsleak/src/main/kotlin/com/ventouxlabs/netlens/feature/dnsleak/DnsLeakScreen.kt
---

A shared result word goes on a state only when the meaning is identical, because a near match turns an unknown into a claim. LanScan's closedOrFiltered count includes closed ports, so it must not read 'Blocked or filtered'. CellTower's PermissionPrompt also shows before anyone was asked, so it must not read 'No permission'. Monitor's NoData (no stored EndpointCheck) and History's missing measuredLatencyMs do not show that nothing was tested. Diagnosis 'Not attempted' strings are reused by its exported report, so rewording them changes an export. core:ui holds only the words some screen uses, because an unused term rots unchecked.
