---
title: "The notices task's output folder is not the one core:iperf's build script sets"
author: Bearyjd
date: 2026-12-14
branch: test/notices-and-throughput-coverage
id: l-d3c71b68
scope: repo
status: active
src: agent
touches:
  - core/iperf/build.gradle.kts
---

## Decided
tools/test_iperf_notices_task.py reads the generated notices from core/iperf/build/generated/assets/generateIperfNotices, because addGeneratedSourceDirectory replaces the outputDir that core/iperf/build.gradle.kts sets.

## Tried and ruled out
Reading build/generated/iperf-notices, the path the script's outputDir.set names: the file is never written there.

## Watch out
Because the path comes from AGP, an AGP upgrade can move it and fail the control case of that test.
