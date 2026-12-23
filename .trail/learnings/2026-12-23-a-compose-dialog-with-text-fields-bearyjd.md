---
title: A Compose dialog with text fields hangs a Robolectric test as soon as it opens
author: Bearyjd
date: 2026-12-23
branch: feat/wol-target-address-port
id: l-de0e247d
scope: repo
status: active
src: agent
touches:
  - "feature/wol/src/main/kotlin/com/ventouxlabs/netlens/feature/wol/WolScreen.kt#TargetDialog"
---

## Decided
TargetDialog in WolScreen takes a DialogFrame: an AlertDialog in the app, an inline Column in WolTargetDialogTest. The tests then type into the real fields and tap the real buttons, because a text field in a dialog window never goes idle under Robolectric.

## Tried and ruled out
The hang is not only about typing: just opening the AlertDialog with its two original text fields gives AppNotIdleException. It also happened with SemanticsActions.SetText (no focus), with mainClock.autoAdvance = false, and with native graphics mode.

## Watch out
The dialog window itself (scrolling, keyboard, large font) is not covered by any JVM test; check it on a device.
