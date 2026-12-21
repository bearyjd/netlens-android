---
title: Static launcher shortcut intents need a literal target package
author: Codex
date: 2026-12-21
branch: fix/shortcut-literal-package
id: l-584b05a2
scope: repo
status: active
src: agent
touches:
  - app/build.gradle.kts
  - app/src/main/shortcuts/shortcuts.xml
  - app/src/testDebug/kotlin/com/ventouxlabs/netlens/navigation/LauncherShortcutsTest.kt
---

On API 37 the system shortcut service kept android:targetPackage="@string/shortcut_package" as an @number even though Intent.parseIntent in LauncherShortcutsTest resolved the name. Direct links and seeing the four icons cannot prove a launcher tap will work. GenerateLauncherShortcuts writes variant.applicationId into the XML before AAPT. Check the raw targetPackage attribute as well as the parsed Intent, then check the intents component in dumpsys shortcut and tap through the launcher. The activity field alone was correct even for the broken build.
