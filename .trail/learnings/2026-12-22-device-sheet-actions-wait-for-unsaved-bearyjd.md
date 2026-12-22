---
title: Device sheet actions wait for unsaved edits instead of keeping a draft
author: Bearyjd
date: 2026-12-22
branch: feat/device-actions
id: l-d966e1e8
scope: repo
status: active
src: agent
touches:
  - feature/devices/src/main/kotlin/com/ventouxlabs/netlens/feature/devices/DeviceDetailSheet.kt
  - app/src/main/kotlin/com/ventouxlabs/netlens/navigation/ToolQuery.kt
---

## Decided
"Check ports" and "Wake" in the device detail sheet are disabled while the editor holds unsaved changes or a save is running. The sheet is not dismissed on navigation, so Back returns to the same device, like the host sheet in LAN Scan.

## Tried and ruled out
Not built, ruled out on reading the code: keeping the typed text across navigation. The guarded save needs the values the editor opened with, so both the edit and its base would have to be saved and restored together. Saving on the way out was ruled out because leaving the sheet must never write a device row.

## Watch out
Giving the Wake-on-LAN route a MAC query also changed History: "run again" on a Wake-on-LAN entry now fills in its recorded MAC, where it used to open the tool blank. It passes the MAC explicitly because the default is the row's label, which could itself look like another device's MAC. Nothing is sent.

A draft from a refused save lives in the ViewModel, so it refills the editor whenever the sheet is composed again. Opening a tool drops it, since the actions are only enabled when it has been undone. Rotation still brings an undone draft back.

"Compose did not get idle" in ShareChooserTest or LatencyConfigDialogRestoreTest can come from test order, not load. Seen when ShareActivityTest ran after WolPrefillNavigationTest in the same JVM (the FOSS order, not the GPlay one); idling the main looper at the end of ShareActivityTest fixed it.
