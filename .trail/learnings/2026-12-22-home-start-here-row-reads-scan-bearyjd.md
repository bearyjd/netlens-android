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

The Home "Start here" row in StartHere.kt decides "no LAN scan saved" from history_lanscan (LanScanHistoryDao.getRecent(1)), not known_devices, because a saved scan is what the row names. So clearing history, or RetentionPruner dropping old entries, brings the row back even though the device inventory is intact. It shows nothing under a VPN or on mobile data: the active interface is not a LAN there, and the check deliberately does not look for Wi-Fi underneath the VPN.
