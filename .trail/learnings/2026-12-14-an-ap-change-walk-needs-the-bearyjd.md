---
title: An AP-change walk needs the phone on the mesh network and a wireless debug link that survives the switch
author: Bearyjd
date: 2026-12-14
branch: docs/wifi-survey-ap-change-walk
cost: { minutes: 22, tokens: 55877 }
id: l-5d7a6b1e
scope: repo
status: active
src: agent
touches:
  - core/data/schemas/com.ventouxlabs.netlens.core.data.NetLensDatabase/23.json
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/NetLensDatabase.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/dao/LanThroughputHistoryDao.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/di/DataModule.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/model/HistoryDetailData.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/model/LanThroughputHistoryEntry.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/repository/HistoryRepository.kt
  - core/data/src/test/kotlin/com/ventouxlabs/netlens/core/data/MigrationTest.kt
  - core/data/src/test/kotlin/com/ventouxlabs/netlens/core/data/preferences/SavedPingTargetHistoryTest.kt
  - core/data/src/test/kotlin/com/ventouxlabs/netlens/core/data/repository/HistoryRepositoryLanThroughputTest.kt
---

## Decided
To verify a Wi-Fi survey AP change, join the phone to the multi-node mesh SSID by hand first. A single-AP network such as home-5g cannot roam, so a walk there only ever reads the same AP. Drive the phone with wireless ADB: `adb tcpip 5555` while it is on USB, then `adb connect <ip>:5555`.

## Tried and ruled out
Capturing in the bedroom and the living room right away: the phone stays on the first AP (about -61 dBm, 48 Mbps) for roughly 30 seconds after arriving, so the capture reads the same AP. Wait for the connected BSSID to change before capturing.
Pairing-code Wireless debugging: not needed when the phone is already authorized over USB.

## Watch out
Switching SSID changes the phone's IP and drops the adb link. Find it again with a port-5555 probe over the subnet (`bash -c "echo > /dev/tcp/192.168.1.N/5555"` in a loop); nmap is not installed on tower.
One node has a different BSSID per radio (2.4 GHz vs 5/6 GHz), so a band change on the same node may read as an AP change. This was not tested.
Restore afterward: screen_off_timeout (60000 on the Fold), `adb usb`, and the original SSID.

In the code: docs/handoffs/unreleased-review-2026-12-07.md, section "Pixel 10 Pro Fold mesh-node walk".
