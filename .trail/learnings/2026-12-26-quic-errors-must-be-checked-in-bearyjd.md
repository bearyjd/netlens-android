---
title: "QUIC errors must be checked in the shrunk release build, because shrinking changes their text"
author: Bearyjd
date: 2026-12-26
branch: feat/dns-over-quic
id: l-ff637312
scope: repo
status: active
src: agent
touches:
  - feature/dns/src/main/kotlin/com/ventouxlabs/netlens/feature/dns/engine/DoqClient.kt
  - feature/dns/src/test/kotlin/com/ventouxlabs/netlens/feature/dns/engine/DoqClientTest.kt
---

## Decided
- The class name that Kwik puts in front of an error's reason is removed by its shape (one word, then a colon), not by what it says. Shrinking renames the class, so the release app showed "O6.a: servername does not match" while every desktop test passed.

## Tried and ruled out
- Using badssl.com to check that a wrong certificate is refused over QUIC: it does not answer QUIC, so the lookup only times out and proves nothing.

## Watch out
- After a Kwik update, check a refused certificate in the shrunk build on an emulator, not only in the unit tests.
- A public DNS server reached through a nip.io name gives a real server whose certificate is for another name. Quad9 and Control D reach the app's own name check; AdGuard refuses the unknown name itself, so it does not test the app.

In the code: quicFailureReason in DoqClient.kt. Addresses used: quic://9.9.9.9.nip.io and quic://76.76.2.11.nip.io.
