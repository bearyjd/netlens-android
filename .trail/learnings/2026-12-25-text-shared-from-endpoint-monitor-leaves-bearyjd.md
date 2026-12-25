---
title: "Text shared from Endpoint Monitor leaves out logins, queries and raw error messages"
author: Bearyjd
date: 2026-12-25
branch: feat/share-remaining-tools
id: l-d2141cd4
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - feature/monitor/src/main/kotlin/com/ventouxlabs/netlens/feature/monitor/MonitorExport.kt
  - feature/monitor/src/main/kotlin/com/ventouxlabs/netlens/feature/monitor/MonitorScreen.kt
  - feature/monitor/src/main/res/values/strings.xml
  - feature/monitor/src/test/kotlin/com/ventouxlabs/netlens/feature/monitor/MonitorExportTest.kt
  - feature/posture/build.gradle.kts
  - feature/posture/src/main/kotlin/com/ventouxlabs/netlens/feature/posture/PostureExport.kt
  - feature/posture/src/main/kotlin/com/ventouxlabs/netlens/feature/posture/PostureScreen.kt
  - feature/posture/src/main/res/values/strings.xml
  - feature/posture/src/test/kotlin/com/ventouxlabs/netlens/feature/posture/PostureExportTest.kt
---

## Decided
Copied or shared Endpoint Monitor text keeps only the scheme, host, port and path of an address. "?…" marks a query or fragment that was cut. Wi-Fi Audit text counts the findings the user dismissed, so a short list does not read as a clean result.

In the code: `feature/monitor/src/main/kotlin/com/ventouxlabs/netlens/feature/monitor/MonitorExport.kt` (`shareableUrl`), called from `feature/monitor/src/main/kotlin/com/ventouxlabs/netlens/feature/monitor/MonitorScreen.kt` (`MonitorContent`).

## Tried and ruled out
- Sharing the saved error text of a failed check: a timeout message quotes the whole address, including any token in the query. The text says "no response" instead.

## Watch out
- The path is kept, because it tells two checks on one server apart. A path can hold an ID too.
