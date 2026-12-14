---
title: "Wi-Fi scan freshness: capture time and TalkBack announcements"
author: Bearyjd
date: 2026-12-14
branch: feat/wifi-scan-freshness
id: l-9c78f250
scope: repo
status: active
src: agent
---

Wi-Fi scan freshness (roadmap 0092). Capture time is the newest ScanResult.timestamp converted from time-since-boot, not the moment the app got the broadcast, because WifiManager hands back cached results after a throttled or failed scan; with no usable timestamp the screen says unknown. Refresh events are spoken with announceForAccessibility keyed on refreshId, not a Compose liveRegion: two identical FAILED states in a row would be silent if RUNNING were never drawn between them. A refused startScan() answers synchronously, so WifiViewModel holds RUNNING for at least MIN_RUNNING_MS; without it, Try again on an already-failed screen looks dead. Unverified on a phone: real TalkBack output and how often Android sends EXTRA_RESULTS_UPDATED=false (task 0105).
