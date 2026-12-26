---
title: DNS over QUIC uses Kwik with a reduced set of options and takes server names only
author: Bearyjd
date: 2026-12-26
branch: feat/dns-over-quic
id: l-4c75236e
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - README.md
  - app/proguard-rules.pro
  - app/src/main/kotlin/com/ventouxlabs/netlens/ui/settings/SettingsScreen.kt
  - app/src/main/kotlin/com/ventouxlabs/netlens/ui/settings/SettingsViewModel.kt
  - app/src/main/res/values/strings.xml
  - app/src/testDebug/kotlin/com/ventouxlabs/netlens/ui/settings/SettingsNoticesTest.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/preferences/EncryptedDnsUrl.kt
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/preferences/UserPreferencesRepository.kt
  - core/data/src/test/kotlin/com/ventouxlabs/netlens/core/data/preferences/UserPreferencesRepositoryTest.kt
---

## Decided
- DNS over QUIC uses the Kwik library: Android has no public API for a raw QUIC stream, and Kwik is plain Java (about 200 KB in the shrunk app) with a licence that fits AGPL. DNS over TLS needs no library.
- One connection per query, for TLS and QUIC. A failed encrypted query stays failed, never retried over plain DNS.
- Only the P-256, P-384 and P-521 key exchanges and the AES ciphers are offered. Kwik's X25519 and ChaCha20 need classes that Android 10 lacks.
- A quic:// server must be a name. Kwik checks certificates against names only, so an IP address would always fail. tls:// takes both.

## Tried and ruled out
- Turning off Kwik's host check and doing our own after connecting: it would let IP addresses work, but a mistake there would silently accept any server.

## Watch out
- Before updating Kwik, compare it with the API list of the oldest supported Android version. The unit tests run on desktop Java and cannot notice a missing Android class.
- Kwik's test server throws a bare NullPointerException when it has no logger.

In the code: DoqClient.kt, DotClient.kt and DnsWire.kt in feature/dns, EncryptedDnsUrl.kt in core/data. API check: animal-sniffer with com.toasttab.android:gummy-bears-api-29.
