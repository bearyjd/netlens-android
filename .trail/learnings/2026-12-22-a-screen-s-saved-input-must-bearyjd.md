---
title: "A screen's saved input must not share a name with its route argument, and the main screen hides its launch intent from Navigation"
author: Bearyjd
date: 2026-12-22
branch: fix/roadmap-run-cleanup
id: l-69b8db24
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - app/src/main/kotlin/com/ventouxlabs/netlens/MainActivity.kt
  - app/src/testDebug/kotlin/com/ventouxlabs/netlens/ShareActivityTest.kt
  - app/src/testDebug/kotlin/com/ventouxlabs/netlens/navigation/WolPrefillNavigationTest.kt
  - feature/wol/src/main/kotlin/com/ventouxlabs/netlens/feature/wol/WolViewModel.kt
---

## Decided
- A field kept in saved state gets a key that differs from every argument of its route. Navigation copies route arguments, defaults included, into the same saved state, so a blank default argument replaces the field's own default.
- The main activity resolves its vetted link first and then clears its intent, as the share screen already did. Navigation reads the activity intent by itself and would accept any screen and arguments another app puts in the extras, skipping the link checks.

## Tried and ruled out
- Using the argument's own name as the saved key. Opening Wake-on-LAN from Home then showed an empty broadcast address and Send failed. ViewModel tests missed it because they build saved state without route arguments, and tests that open the screen prefilled missed it because the prefill repairs the field.
- Typing into the add-target dialog in a Robolectric Compose test: a text field in a dialog never goes idle there. The shared field is tested on the main form instead.

## Watch out
- When a route gains an argument, also test opening it with no arguments through the real nav host.

In the code: KEY_BROADCAST = "broadcastInput" in WolViewModel, the "broadcast" navArgument in NetLensNavHost, setIntent(Intent()) in MainActivity, tests WolPrefillNavigationTest and ShareActivityTest.
