---
title: The throughput library has to build identically from any folder for F-Droid
author: Bearyjd
date: 2026-12-14
branch: feat/fdroid-iperf-srclib
cost: { minutes: 46, tokens: 224525 }
id: l-390c0329
scope: repo
status: active
src: agent
touches:
  - docs/fdroid-mr-1.8.0.md
  - core/iperf/src/main/cpp/CMakeLists.txt
  - app/build.gradle.kts
---

## Decided
The native build maps source and build paths out of the compiled library and links it without a build ID, and the app module pins the same NDK as the module that compiles the library.

## Tried and ruled out
Two builds in the same folder matched, which looked like proof but was not: a build from another path differed in the native library only, because debug info holds absolute paths and the build ID is hashed from it before stripping.
Comparing against a git worktree: the Android plugin cannot read a worktree, so the version-control file differs. Compare against a real clone.

## Watch out
Cross-host and F-Droid buildserver reproducibility are still unverified.
The app strips all merged native libraries with its own NDK, so a host that lacks the default NDK would ship them differently.

In the code: core/iperf/src/main/cpp/CMakeLists.txt (ffile-prefix-map, build-id=none), app/build.gradle.kts ndkVersion, -Piperf.srcDir, docs/fdroid-mr-1.8.0.md.
