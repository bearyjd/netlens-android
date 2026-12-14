---
title: "iperf's LICENSE file is not the full list of notices in its source"
author: Bearyjd
date: 2026-12-14
branch: docs/iperf-license-audit
id: l-a86841ac
scope: repo
status: active
src: agent
touches:
  - core/iperf/build.gradle.kts
---

## Decided
The notices asset appends two notices that iperf 3.22.1's LICENSE does not carry: the dscp.c header and the NetBSD block above getline() in iperf_util.c. The NetBSD code is preprocessed out under the checked-in iperf_config.h; its notice ships anyway so a regenerated config cannot compile it in without one.

## Tried and ruled out
Reading only file headers and the LICENSE file: that misses the NetBSD notice, which sits hundreds of lines into iperf_util.c.

## Watch out
On an iperf upgrade, search whole files for "Copyright", not just headers. docs/iperf-license-audit.md says how to list the compiled files.
