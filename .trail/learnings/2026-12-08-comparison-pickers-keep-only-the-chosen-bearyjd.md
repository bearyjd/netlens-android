---
title: Comparison pickers keep only the chosen IDs across rotation and ask for weak-match confirmation again
author: Bearyjd
date: 2026-12-08
branch: feat/scan-snapshot-evidence
cost: { minutes: 16, tokens: 154345 }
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
The CI release-build step and release.yml run `assembleRelease bundleRelease` with `--no-parallel --max-workers=1`. Parallel release lint runs out of the 2 GiB heap analysing the Wi-Fi screen; the serial run passes at the same heap.

## Tried and ruled out
Saving the loaded snapshots or the confirmation flag: it would restore a weak-key match the user never re-confirmed on the recreated screen, and stores hostile device text in saved state.
Raising the shared Gradle heap: it changes every local and CI build to fix one lint step, so it was left as a separate decision. Re-running the failed job: the out-of-memory error reproduced locally, so it is not a flake.

## Watch out
Compose restoration tests recreate the activity with Robolectric. In the Wi-Fi test, scroll to the compare button before tapping. Physical rotation and fold are still unverified on the Pixel.

In the code: SavedScanComparisonRestorationTest (feature/lanscan) and SurveyComparisonRestorationTest (feature/wifi).
The same job also logged an R8 failure with an ART startup-profile parse error. It passed in the serial local build, so it looks knocked on by the heap failure, but that is not proven. If release-build still fails after the serial change, treat the R8 profile error as a separate problem. release.yml must keep mirroring the CI step.

In the code: .github/workflows/ci.yml and .github/workflows/release.yml release build step; org.gradle.jvmargs in gradle.properties.
