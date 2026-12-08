---
title: Retarget stored alerts during merges rather than depending on the bounded merge log
author: Bearyjd
date: 2026-12-06
branch: feat/scan-snapshot-evidence
id: l-dd6a4910
scope: repo
status: active
src: agent
touches:
  - "core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/dao/DeviceIdentityDao.kt#mergeDevices"
  - "core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/dao/KnownDeviceDao.kt#recordAlert"
  - "core/scan/src/main/kotlin/com/ventouxlabs/netlens/core/scan/DeviceInventoryRepository.kt#recordAndNotify"
---

## Decided
Device alert history is recorded at the inventory notification attempts before Android permission checks, using display-safe snapshots, and capped by insertion order. The same merge transaction moves device_alerts.deviceId to the living survivor without changing the captured text.

## Tried and ruled out
A history row linked only to the original device id plus a lookup through merge_log. The merge log is bounded and can be pruned independently, so an old alert might become unopenable and outlive intentional deletion.

## Watch out
User delete and clear must remove device_alerts in the same transaction. recordAlert rechecks the device inside its transaction so a notification attempt cannot restore history after a user delete. History shows discovery events, not delivery receipts and not an excuse to add a mute toggle that cannot suppress a duplicate row.
