---
title: "Comparison pickers keep only chosen IDs; rotation is device-verified, folding is not, and phone checks need the separate test package"
author: Bearyjd
date: 2026-12-13
branch: docs/record-device-verification
cost: { minutes: 1, tokens: 3416 }
id: l-57a48653
scope: repo
status: active
replaces: l-af661885
src: agent
touches:
  - feature/lanscan/src/test/kotlin/com/ventouxlabs/netlens/feature/lanscan/SavedScanComparisonRestorationTest.kt
  - feature/wifi/src/test/kotlin/com/ventouxlabs/netlens/feature/wifi/SurveyComparisonRestorationTest.kt
  - ".github/workflows/ci.yml"
  - ".github/workflows/release.yml"
---

## Decided
LAN Scan and Wi-Fi survey comparison pickers persist only the two selected IDs through recreation, not scan or survey data. Wi-Fi results reload for those IDs. A LAN weak-network match must be confirmed again after recreation; that confirmation is deliberately not persisted. Rotation now holds on two real phones (picker selection kept, Wi-Fi results reloaded, LAN confirmation asked again). Folding or unfolding with a picker open is still unverified.
The release-build step in ci.yml and release.yml runs with --no-parallel --max-workers=1, because parallel release lint exhausts the 2 GiB Gradle heap analysing the Wi-Fi screen. This was carried forward from the earlier note this replaces.

## Tried and ruled out
Persisting the loaded snapshots or the confirmation flag: it would restore a weak-key match the user never re-confirmed and keeps hostile device text in saved state.
Raising the shared Gradle heap or re-running the failed job: the out-of-memory error reproduced locally, so it was not a flake and the serial build was the narrower fix.
Updating the installed debug app in place for phone checks: its signing key differs from a freshly built debug key, so it needs an uninstall that wipes its data. Use the separate phone-check package, signed with the debug key, which updates in place.

## Watch out
Weak-key confirmation only appears with the VPN off. With an always-on VPN, saved scans carry no network key and the comparison explains why, so a check with the VPN on cannot show it.
A stationary phone cannot produce an access-point change or a non-zero signal delta; that needs a walk between mesh nodes. A locked phone cannot be driven over adb, and a foldable has two displays, so a screenshot needs an explicit display id.
If release-build still fails after the serial change, treat the R8 startup-profile parse error as separate; it looked like a knock-on of the heap failure.

In the code: SavedScanComparisonRestorationTest, SurveyComparisonRestorationTest, and the release build step in ci.yml and release.yml.
