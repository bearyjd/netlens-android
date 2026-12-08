---
title: iPerf3 cross-builds for Android but still needs a LAN routing and cancellation proof
author: Bearyjd
date: 2026-12-07
branch: feat/scan-snapshot-evidence
id: l-d23ed544
scope: repo
status: active
src: agent
touches:
  - docs/backlog/competitive-feature-roadmap.md
---

## Decided
Use ESnet's pinned source, not a downloaded Android executable, for a future LAN-throughput runtime harness. See 2026-12-07-lan-throughput-feasibility.md for source digest, NDK and release gates.

## Tried and ruled out
A third-party executable would not prove cancellation or correct per-socket network routing. Reimplementing the protocol was not needed for the build feasibility check: libiperf.so builds directly for arm64-v8a and x86_64 at API 29 without OpenSSL.

## Watch out
Both clean same-host builds matched after stripping debug symbols, and readelf confirmed 16 KB ELF alignment. Neither proves APK alignment, on-device loading or F-Droid reproducibility. Prove runtime routing and stopping before wiring UI or History.
