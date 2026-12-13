---
title: iPerf3 bridge must close the sockets itself after a cancel or error
author: Bearyjd
date: 2026-12-13
branch: master
cost: { minutes: 14, tokens: 466508 }
id: l-2e7d056f
scope: repo
status: active
src: agent
touches:
  - docs/etat-major/features/netlens/0091-roadmap.md
  - docs/etat-major/features/netlens/0092-roadmap.md
  - docs/etat-major/features/netlens/0093-roadmap.md
  - docs/etat-major/features/netlens/0094-roadmap.md
  - docs/etat-major/milestones/netlens/m4-roadmap.md
  - docs/etat-major/milestones/netlens/m5-roadmap.md
  - docs/etat-major/milestones/netlens/m6-roadmap.md
  - docs/etat-major/research/0092-chatgpt-research.md
  - docs/etat-major/visions/netlens.md
  - docs/backlog/competitive-feature-roadmap.md
---

## Decided
The LAN throughput bridge sweeps its own sockets after every run. It records each client socket (fd plus inode) in the per-socket hook, and after the run closes any that are still the same socket. Cancel is `shutdown(fd, SHUT_RDWR)` on those sockets from another thread.

## Tried and ruled out
Relying on `iperf_free_test` to release the session. It frees the stream objects but does not close their sockets. libiperf closes them only in `iperf_client_end`, which the cancel and error paths skip. On a Pixel 8 Pro, open sockets grew by one per cancelled or failed run (11 to 16 over five cancels). Calling `iperf_client_end` on a dead connection was not tried, because it sends protocol messages and a summary.
Checking the same inode, not just the fd number, avoids closing a descriptor another thread reused.

## Watch out
With a non-bypassable VPN (Tailscale advertising the LAN subnet), `android_setsocknetwork` to Wi-Fi fails with EPERM, and an unbound socket silently goes through the tunnel and reaches the server from the router's address. So the refuse-when-default-network-is-VPN rule is required, not optional.

In the code: the spike harness lives outside the repo; results are in docs/superpowers/specs/2026-12-07-lan-throughput-feasibility.md.
