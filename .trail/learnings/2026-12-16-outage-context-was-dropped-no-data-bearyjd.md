---
title: "Outage context was dropped: no data provider fits an open-source app with a paid version"
author: Bearyjd
date: 2026-12-16
branch: master
cost: { minutes: 29, tokens: 15580 }
id: l-dd8efef4
scope: repo
status: active
src: agent
---

## Decided
The maintainer dropped the regional outage lookup on 2026-12-16. Do not reopen without a provider whose terms let a free and paid AGPL app query it.

## Tried and ruled out
- Cloudflare Radar: unauthenticated requests are rejected, a token cannot ship in an open-source app, and the data is CC BY-NC 4.0, which may conflict with the paid Play version. A user-supplied token avoids the secret but not the licence question.
- IODA: no published API or reuse terms found; the API did not answer on 2026-12-14.
- A NetLens proxy: contradicts the privacy policy statement that no request goes through the developer.
- Service status pages: a different feature (is this service down) with a list to maintain.

## Watch out
The lookup fails when the connection is fully down, which is when it is wanted, and "no reports" does not mean "no outage".

In the code: the spec section "Outage context" in the later-candidates feasibility spec keeps the full reasoning.
