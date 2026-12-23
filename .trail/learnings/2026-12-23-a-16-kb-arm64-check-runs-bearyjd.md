---
title: "A 16 KB arm64 check runs in plain QEMU, without a phone or the Android emulator"
author: Bearyjd
date: 2026-12-23
branch: ci/16kb-arm64-load
id: l-8066cdc3
scope: repo
status: active
src: agent
touches:
  - docs/backlog/competitive-feature-roadmap.md
  - docs/backlog/next-phase-roadmap-proposal-2026-12-17.md
  - docs/superpowers/specs/2026-12-07-lan-throughput-feasibility.md
---

## Decided
Check arm64 libraries for 16 KB pages by booting the 16 KB kernel of Google's arm64 Android 15 image in software QEMU and starting Android's own runtime and linker with a small init. It takes about two minutes and loads the libraries straight from the released APK. In the code: tools/arm64_16k/run.sh.

## Tried and ruled out
Switching the test Pixel to 16 KB pages: Android's developer option can require unlocking and wiping the phone. A full Android boot was not attempted, because the image expects the Android emulator's own virtual devices. A separate "system" linker namespace: the linker then loads a second libc and every library fails, even a good one.

## Watch out
Loading is not enough: the Android 15 linker accepts some 4 KB layouts (separated segments), and they crash only when their code runs. So check the LOAD alignment of every library in the APK too, and keep the 4 KB control, which must fail to load. Use the Android 15 image: Android 16 can run 4 KB-aligned libraries in a compatibility mode. Binding a socket to a Wi-Fi network needs netd, so this does not cover it. The release build removes unused native methods such as openFds.
