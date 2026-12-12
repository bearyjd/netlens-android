---
title: Wi-Fi survey comparison skips repeated names and reports AP changes only across adjacent captures
author: Bearyjd
date: 2026-12-06
branch: feat/scan-snapshot-evidence
id: l-13ea25b2
scope: repo
status: active
src: agent
---

## Decided
Compare two completed nonempty survey snapshots by a unique normalized spot name on each side, and measure later minus earlier RSSI based on session start, not selection order.

## Tried and ruled out
Matching repeated room labels by position or averaging together every capture of a name: this can silently compare different locations, so flag repeated names as skipped instead.

## Watch out
A recorded BSSID is the dominant AP in one capture burst, not the full association timeline. accessPointChanges follows saved capture order independently of how the UI sorts, and must not bridge missing or placeholder BSSIDs. Keep full BSSIDs out of the comparison UI.
