---
title: "TLS Inspector reports a certificate name mismatch and still shows the chain, instead of failing the connection"
author: Bearyjd
date: 2026-12-14
branch: fix/tls-hostname-check
id: l-2f79e215
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/TlsScreen.kt
  - feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/TlsViewModel.kt
  - feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/engine/TlsInspectorImpl.kt
  - feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/model/TlsInspectResult.kt
  - feature/tls/src/main/res/values/strings.xml
  - feature/tls/src/test/kotlin/com/ventouxlabs/netlens/feature/tls/SavedTlsTargetsViewModelTest.kt
  - feature/tls/src/test/kotlin/com/ventouxlabs/netlens/feature/tls/TlsHostileTextTest.kt
  - feature/tls/src/test/kotlin/com/ventouxlabs/netlens/feature/tls/TlsTargetFormTest.kt
  - feature/tls/src/test/kotlin/com/ventouxlabs/netlens/feature/tls/TlsViewModelTest.kt
---

## Decided
The name check runs after the handshake with the platform's HTTPS verifier, and the result carries the verdict. This is an inspection tool, so a wrong-name certificate is something the user needs to see.

## Tried and ruled out
Setting the socket's endpoint identification algorithm: the handshake then fails and there is no chain to show. Writing our own name matching: security-sensitive and already done by the platform.

## Watch out
A raw SSLSocket checks only the chain. The desktop JDK's default verifier always says no, so unit tests can only check the wiring with a fake; real matching has to be tried on Android.

In the code: TlsInspectorImpl.namesHost, TlsInspectResult.namesHost.
