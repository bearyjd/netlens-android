---
title: Swipe-to-scan revalidates the shown subnet before starting
author: Bearyjd
date: 2026-12-06
branch: feat/scan-snapshot-evidence
id: l-8c7fcbf1
scope: repo
status: active
src: agent
touches:
  - "feature/lanscan/src/main/kotlin/com/ventouxlabs/netlens/feature/lanscan/LanScanViewModel.kt#startSmartScan"
  - "feature/lanscan/src/main/kotlin/com/ventouxlabs/netlens/feature/lanscan/LanScanScreen.kt#SmartScanAction"
---

## Decided
SmartScanAction reuses the directional swipe classifier and accessibility action from swipeToFillSuggestion. An intentional tap or completed swipe fills and starts the displayed range; scrolling, entering the screen and deep-link prefill never start it.

## Tried and ruled out
Calling the normal automatic scan action on release could scan a different subnet if the phone moved while the suggestion was visible. startSmartScan reads the current subnet again and refuses to start when it no longer matches the displayed value.

## Watch out
The recommendation is limited to IPv4 Wi-Fi or Ethernet ranges the sweep can cover. Do not choose a VPN's own range as a smart default or replace a nonempty custom entry.
