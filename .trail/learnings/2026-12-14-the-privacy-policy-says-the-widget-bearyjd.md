---
title: "The privacy policy says the widget refresh runs even with no widget, because the app schedules it on every start"
author: Bearyjd
date: 2026-12-14
branch: docs/privacy-lan-throughput
id: l-18065130
scope: repo
status: active
src: agent
touches:
  - docs/PRIVACY_POLICY.md
  - fastlane/metadata/android/en-US/full_description.txt
---

## Decided
- The policy describes the background refresh as starting once the app is opened, not once a widget is added, because that is what the code does. Allowing the IPinfo lookup on the IP Info screen therefore also lets the background refresh call ipinfo.io.
- In the code: `NetLensApplication.onCreate` calls `enqueuePeriodicWidgetRefresh` unconditionally, `WidgetRefreshWorker.doWork` never checks for a placed widget, and no receiver's `onDisabled` cancels `widget_refresh_periodic`.
## Watch out
- This was documented, not fixed. If the worker is later gated on a placed widget, narrow the wording in `docs/PRIVACY_POLICY.md` in the same change.
