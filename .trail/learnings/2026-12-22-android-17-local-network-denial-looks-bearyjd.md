---
title: "Android 17 local-network denial looks like a timeout for TCP, so detect it from the permission, not from socket errors"
author: Bearyjd
date: 2026-12-22
branch: docs/android17-device-matrix
id: l-0de18a90
scope: repo
status: active
src: agent
touches:
  - docs/backlog/android17-readiness-2026-12-22.md
---

## Decided
The "blocked by permission" state for Android 17 (target 37) must come from checkSelfPermission(ACCESS_LOCAL_NETWORK), not from socket errors. With the permission denied, a LAN TCP connect just times out (no errno), which is indistinguishable from a host that is down. ICMP to a LAN host fails fast with sendmsg EPERM. Public traffic and TCP to the gateway on port 53 are unaffected. Grant/revoke takes effect within 5 s, with no process restart.
The target-37 bump has to ship with an explicit permission check and a "Local network access" state before LAN tools run. Denied results look like valid data: the port scan reports open ports as "Closed", the LAN scan finds only the phone itself and still saves that to History, and ping shows 100% loss. Only Wake-on-LAN surfaces an error, and it is the raw "sendto failed: EPERM".

## Watch out
- A never-launched debug install is blocked from ALL network (APP_STANDBY|APP_BACKGROUND), so run-as probes fail even for public hosts. Add the package to `cmd deviceidle whitelist +<pkg>` while probing, and remove it afterwards.
- toybox nc can't set SO_BROADCAST or join a multicast group, so its multicast/broadcast results are inconclusive. Those need the app's own code.

In the code: results table in docs/backlog/android17-readiness-2026-12-22.md (Pixel 8 Pro, API 37.2, 2026-12-22).
- NsdManager discovery without the permission opens the system NsdPickerActivity ("Choose a device to connect"), once per discoverServices call. The mDNS screen browses ~8 types in parallel, so the user gets 8 dialogs in a row.
- Revoking kills the process at once. A LAN scan killed 4 s in still showed up in History as a normal scan.
- `cmd jobscheduler run -f` doesn't run WorkManager periodic work early: WorkManager sees it isn't due and reschedules it. Background Device Watch has to be tested by waiting for the hourly run.
- Traceroute and ping to public hosts are unaffected.

In the code: results table in docs/backlog/android17-readiness-2026-12-22.md; parallel browse at MdnsViewModel.startScan.
