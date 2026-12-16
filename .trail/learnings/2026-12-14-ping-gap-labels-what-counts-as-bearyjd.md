---
title: "Ping gap labels: what counts as evidence, and why Pause exists"
author: Bearyjd
date: 2026-12-14
branch: feat/ping-gap-recovery
id: l-9357f4cf
scope: repo
status: active
src: agent
touches:
  - "feature/ping/src/main/kotlin/com/ventouxlabs/netlens/feature/ping/engine/PingTimeoutFiller.kt#reconcile"
---

Decided: a missing reply is labelled by what is known. A later sequence number makes it an inferred timeout; silence alone (watchdog row, or the fill when a fixed run ends) reads as send not confirmed, because ping also exits normally with no output for a name it cannot resolve. Continuous Pause/Resume was added for feature 0091 because nothing else produced an intentionally unsampled interval: Stop then Start clears the results. Ruled out: offsetting sequence numbers after a resume, since gap filling would invent timeouts across the pause; each ping process is its own segment instead. Watch out: the 0091 decision record still says postponed, so check with the owner before extending this.
