---
title: "compileSdk 36 is blocked by Paparazzi, not by app code"
author: Bearyjd
date: 2026-12-22
branch: docs/android17-readiness
id: l-45d7b2ba
scope: repo
status: active
src: agent
touches:
  - docs/HANDOFF.md
  - gradle/libs.versions.toml
---

## Decided
Stay on compileSdk 35 for now. Raising it to 36 builds both flavors with no source change, but every Paparazzi render test fails. The same suite passes at 35, so the bump is the cause.

## Tried and ruled out
Paparazzi 2.0.0-alpha06 (the only line newer than 1.3.5): its Gradle plugin needs a JVM 21 to run Gradle, while CI, release and F-Droid builds pin JDK 17. Moving the build JVM is a maintainer decision because it touches the F-Droid recipe.

## Watch out
`:app:lintFossDebug` already fails on master with two errors (StartActivityAndCollapseDeprecated false positive in the tile, CoarseFineLocation). Lint is not in the CI gate, so a red lint run is not caused by your change.

In the code: build-logic/convention/src/main/kotlin/Android{Application,Library}ConventionPlugin.kt (compileSdk), gradle/libs.versions.toml (paparazzi = 1.3.5). Failure: NoSuchElementException in app.cash.paparazzi.internal.Renderer.configureBuildProperties. Full notes: docs/backlog/android17-readiness-2026-12-22.md.
