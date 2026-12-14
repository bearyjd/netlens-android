---
title: A Robolectric Compose test in app needs its SDK pinned
author: Bearyjd
date: 2026-12-14
branch: fix/host-input-findings
id: l-9c4a3801
scope: repo
status: active
src: agent
touches:
  - app/build.gradle.kts
---

Pin `@Config(sdk = [34])` (or lower) on a Robolectric test in `:app`, because its target SDK is 36 and Robolectric needs Java 21 for that sandbox while this repo builds on Java 17. Without it the test fails at `initializationError` ("Android SDK 36 requires Java 21"), which is not a fault in the test body.
Put Compose UI tests in `src/testDebug`, since the test activity is only in the debug manifest.
