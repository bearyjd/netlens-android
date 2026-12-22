---
title: "Home start-here row reads scan history, not the device inventory"
author: Bearyjd
date: 2026-12-22
branch: feat/home-start-here
id: l-4d000564
scope: repo
status: active
src: agent
---

The Home "Start here" row in StartHere.kt decides "no LAN scan in History" from history_lanscan (LanScanHistoryDao.getRecent(1)), not known_devices. The text must say History, not "saved": scans saved as an inventory (lan_scan_inventories, LAN Scan > Saved) survive Clear History and are not checked. So clearing history, or RetentionPruner dropping old entries, brings the row back even though the device inventory is intact. It shows nothing under a VPN or on mobile data: the active interface is not a LAN there, and the check deliberately does not look for Wi-Fi underneath the VPN. The suggestion is its own StateFlow with replayExpirationMillis = 0: inside HomeUiState, WhileSubscribed kept the old value and Home showed the old row again after a scan.
