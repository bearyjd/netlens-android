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

## Watch out
- A never-launched debug install is blocked from ALL network (APP_STANDBY|APP_BACKGROUND), so run-as probes fail even for public hosts. Add the package to `cmd deviceidle whitelist +<pkg>` while probing, and remove it afterwards.
- toybox nc can't set SO_BROADCAST or join a multicast group, so its multicast/broadcast results are inconclusive. Those need the app's own code.

In the code: results table in docs/backlog/android17-readiness-2026-12-22.md (Pixel 8 Pro, API 37.2, 2026-12-22).
