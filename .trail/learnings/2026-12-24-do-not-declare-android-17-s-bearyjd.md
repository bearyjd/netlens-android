---
title: "Do not declare Android 17's local network permission until the app also asks for it"
author: Bearyjd
date: 2026-12-24
branch: docs/android17-local-access
id: l-e8bb9d97
scope: repo
status: active
src: agent
touches:
  - docs/backlog/android17-readiness-2026-12-22.md
---

## Decided
At target 36 the app detects that local network access is off and points to Settings (Nearby devices, Allow). It neither declares nor requests the permission. That comes with the target 37 bump, together with a request before the first LAN tool.

## Tried and ruled out
Declaring the permission early at target 36, so the app could ask for it: on a Pixel 8 Pro with Android 17, updating to a build that declares it switched off the access Android had granted by itself. Every Android 17 user would lose LAN Scan on update.

## Watch out
A build does not need target 37 to be blocked: Android 17 lists the permission for a target 36 app and the user can turn it off. LAN Scan then shows one device and Port Scanner calls open ports closed. In the code: ACCESS_LOCAL_NETWORK, results in docs/backlog/android17-readiness-2026-12-22.md.
