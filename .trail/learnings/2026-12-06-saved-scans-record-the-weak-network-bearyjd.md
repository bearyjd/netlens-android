---
title: "Saved scans record the weak network key too, because Android hides the router's hardware address"
author: Bearyjd
date: 2026-12-06
branch: feat/scan-snapshot-evidence
cost: { minutes: 34, tokens: 256713 }
id: l-38b57df6
scope: repo
status: active
src: agent
touches:
  - feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/TlsScreen.kt
  - feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/TlsTargetForm.kt
  - feature/tls/src/test/kotlin/com/ventouxlabs/netlens/feature/tls/SavedTlsTargetsViewModelTest.kt
  - feature/tls/src/test/kotlin/com/ventouxlabs/netlens/feature/tls/TlsTargetFormTest.kt
  - CHANGELOG.md
  - README.md
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/preferences/SavedTlsTargetRepository.kt
  - core/data/src/test/kotlin/com/ventouxlabs/netlens/core/data/preferences/SavedTlsTargetRepositoryTest.kt
  - docs/CODEMAPS/data.md
  - feature/tls/build.gradle.kts
---

## Decided
A saved scan snapshot stores the best network key available, including the weak router-IP-plus-range hint, with the network label. Whether two weak-key snapshots count as the same network is left open until the comparison is built.
Saved scans do not record identifiers. Their completeness flag is treated as "no problem detected", not proof that every device was looked for.
Device test of saved-scan evidence (Pixel, Tailscale set non-bypassable, only tailnet routes): with the VPN on, a LAN scan still found the Wi-Fi hosts but was saved with no network key and complete = false. Same phone and Wi-Fi with the VPN off: weak l3: key, label and complete = true.

## Tried and ruled out
Storing only the strong, vouched key. It needs the router MAC from the ARP table, which Android denies, so on current phones almost no snapshot would ever be comparable.
Storing each scanned device's identifiers for later snapshot matching. The identity types, resolver and tests make identifiers look populated, but discovery never sets them; only a MAC-derived one is added later, and Android usually hides the MAC. A unit test with hand-built identifiers passed while every real list would have been empty.
Not a migration problem: the v20 to v21 upgrade kept old rows identical. That the cause is the app failing to bind to Wi-Fi, so identity is read from the VPN, is inferred and was not traced.

## Watch out
Two networks with the same router IP and range share the weak key. A comparison must not treat it alone as proof of the same network.

In the code: DeviceInventoryRepository.snapshotNetworkKey, MIGRATION_20_21, docs/superpowers/specs/2026-12-06-inventory-changes-design.md.
mDNS, SSDP and single-ping errors are swallowed, so a scan can miss devices without reporting failure. Anything saying a device was "not seen" is a hint only. Check that production code fills a field before relying on fakes that do.

In the code: LanDevice.identifiers, IdentityPolicy.prepare, DeviceDiscoveryPipelineImpl, toSnapshotDevice.
Anyone comparing saved scans must expect people with an always-on VPN to have no comparable snapshots, and the screen should say why. Settle this before building comparison.

In the code: LanScanViewModel.kt (sweptIdentityRange, networkKey).
