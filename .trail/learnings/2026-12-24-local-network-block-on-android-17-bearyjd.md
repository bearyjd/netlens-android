---
title: "Local network block on Android 17 is read from the permission, never declared or probed"
author: Bearyjd
date: 2026-12-24
branch: feat/local-network-access
id: l-90ed8403
scope: repo
status: active
src: agent
touches:
  - feature/lanscan/src/main/kotlin/com/ventouxlabs/netlens/feature/lanscan/LanScanViewModel.kt
  - feature/devices/src/main/kotlin/com/ventouxlabs/netlens/feature/devices/WatchRunner.kt
---

## Decided
LocalNetworkAccess.isDenied() is true only on SDK 37+, with ACCESS_LOCAL_NETWORK in the package's own requestedPermissions (Android adds it implicitly) and not granted. LanScanViewModel and WatchRunner ask before a run and again before saving, because a blocked sweep finds only the phone itself and would save a scan with every other device missing.

## Tried and ruled out
Declaring ACCESS_LOCAL_NETWORK while targeting SDK 36: updating to a build that declares it revoked the implicit grant on a Pixel 8 Pro. Detecting the block from socket errors: a blocked TCP connect times out with no errno, the same as a host that is down.

## Watch out
WatchRunner checks access before it matches the network. The router's certificate probe is blocked too, so checking later would report a watched network as COULD_NOT_VERIFY.
