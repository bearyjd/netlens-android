---
title: Comparison pickers keep only the chosen IDs across rotation and ask for weak-match confirmation again
author: Bearyjd
date: 2026-12-08
branch: feat/scan-snapshot-evidence
cost: { minutes: 12, tokens: 68053 }
id: l-af661885
scope: repo
status: active
src: agent
touches:
  - ".github/workflows/bump-version.yml"
  - ".github/workflows/ci.yml"
  - ".github/workflows/release.yml"
  - CHANGELOG.md
  - DESIGN.md
  - PRIVACY.md
  - README.md
  - docs/CODEMAPS/architecture.md
  - docs/CODEMAPS/data.md
  - docs/CODEMAPS/dependencies.md
---

## Decided
LAN Scan and Wi-Fi survey comparison pickers persist only the two selected IDs through recreation (rotation, fold), not the scan or survey data. Wi-Fi results reload from the database for those IDs. LAN weak-network matches must be confirmed again after recreation; the confirmation is deliberately not persisted.

## Tried and ruled out
Saving the loaded snapshots or the confirmation flag: it would restore a weak-key match the user never re-confirmed on the recreated screen, and stores hostile device text in saved state.

## Watch out
Compose restoration tests recreate the activity with Robolectric. In the Wi-Fi test, scroll to the compare button before tapping. Physical rotation and fold are still unverified on the Pixel.

In the code: SavedScanComparisonRestorationTest (feature/lanscan) and SurveyComparisonRestorationTest (feature/wifi).
