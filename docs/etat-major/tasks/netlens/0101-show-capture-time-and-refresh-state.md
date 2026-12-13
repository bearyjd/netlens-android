---
id: 0101
title: Show scan capture time and refresh state in Wi-Fi Analyzer
initiative: wifi-analyzer
project: netlens
owner: maintainer
status: draft
priority: 1
milestone: m4
acceptance:
  - A successful refresh shows the new results with their capture time.
  - While a refresh is running the screen says so in text, and a failed refresh is reported rather than silent.
  - When Android gives no capture time for the results, the screen says the time is unknown instead of using the moment the app received them.
---

Draft for maintainer review. Today `WifiViewModel.startScan` sets `lastScanTimestamp`
to `System.currentTimeMillis()` whenever the scanner emits, so results Android
returned from an earlier scan look newly captured. Maps to feature 0092 acceptance a1.

