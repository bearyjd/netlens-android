---
id: 0101
title: Show scan capture time and refresh state in Wi-Fi Analyzer
initiative: wifi-analyzer
project: netlens
owner: maintainer
status: done
accepted_by: bearyjd
accepted_on: 2026-12-27
priority: 1
milestone: m4
acceptance:
  - A successful refresh shows the new results with their capture time.
  - While a refresh is running the screen says so in text, and a failed refresh is reported rather than silent.
  - When Android gives no capture time for the results, the screen says the time is unknown instead of using the moment the app received them.
---

Accepted by the maintainer on 2026-12-27. Built in #282, released in v1.8.0.
Before that, `WifiViewModel.startScan` set `lastScanTimestamp`
to `System.currentTimeMillis()` whenever the scanner emitted, so results Android
returned from an earlier scan looked newly captured. Maps to feature 0092 acceptance a1.

