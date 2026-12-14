---
title: The x86_64 16 KB emulator image emulates the page size on a 4 KB kernel
author: Bearyjd
date: 2026-12-14
branch: ci/16kb-page-load-test
id: l-eb24b3fa
scope: repo
status: active
src: agent
touches:
  - ".github/workflows/pagesize-16k.yml"
  - docs/superpowers/specs/2026-12-07-lan-throughput-feasibility.md
---

## Decided
Describe a pass of .github/workflows/pagesize-16k.yml as "16 KB page-size emulation (4 KB kernel)". Google's x86_64 google_apis_ps16k image keeps the kernel in 4 KB mode and aligns only the addresses exposed to applications to 16 KB, because x86_64 has no 16 KB kernel pages (https://android-developers.googleblog.com/2024/08/adding-16-kb-page-size-to-android.html).

## Watch out
getconf PAGE_SIZE returning 16384 reports the userspace page size and does not show a 16 KB kernel. A 16 KB kernel check needs an arm64 device or image, which would also cover the arm64-v8a library.
