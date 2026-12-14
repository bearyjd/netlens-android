---
title: "Traceroute fails only when its first probe cannot be sent, and counts a later send failure as one lost hop"
author: Bearyjd
date: 2026-12-14
branch: fix/traceroute-findings
id: l-c70dfe5b
scope: repo
status: active
replaces: l-7d195ad8
src: agent
touches:
  - CHANGELOG.md
---

## Decided
A probe that cannot be sent is an error only on the first hop. On later hops it is shown as a timeout and the trace goes on, because each hop is a separate ping and one brief network drop should not cut the path short.

## Tried and ruled out
Failing the trace on any send failure: it lost a mostly complete path during a Wi-Fi handover and saved the partial run to History as if it were whole.

## Watch out
A network that drops for good midway therefore fills the rest with timeouts and is saved as a finished run.

In the code: TracerImpl.trace, `neverSent && ttl == 1`; a missing PING header and a `ping: sendmsg:` line both count as never sent.
