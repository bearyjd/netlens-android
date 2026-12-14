---
title: A wireless ADB advertisement does not mean the phone accepts connections
author: Bearyjd
date: 2026-12-14
branch: docs/throughput-device-checks
cost: { minutes: 10 }
id: l-9355d5e3
scope: repo
status: active
src: agent
touches:
  - docs/superpowers/specs/2026-12-07-lan-throughput-feasibility.md
---

## Decided
Before planning an unattended phone check, run 'adb connect <ip>:5555' and see it succeed. On December 14 'adb mdns services' listed phones on _adb._tcp that answered ping but refused port 5555, so the Wi-Fi loss check through the app could not run.

## Watch out
Turning TCP mode back on needs the phone on USB ('adb tcpip 5555'), so an agent cannot recover this remotely. The host has no iperf3 on PATH; arrange a server before a throughput phone check.
