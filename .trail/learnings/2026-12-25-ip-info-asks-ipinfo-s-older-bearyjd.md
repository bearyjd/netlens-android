---
title: "IP Info asks IPinfo's older IPv6 server, because the newer one needs an account"
author: Bearyjd
date: 2026-12-25
branch: feat/ipinfo-ipv6
id: l-85a52799
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - README.md
  - docs/PRIVACY_POLICY.md
  - feature/ipinfo/src/main/AndroidManifest.xml
  - feature/ipinfo/src/main/kotlin/com/ventouxlabs/netlens/feature/ipinfo/IpInfoScreen.kt
  - feature/ipinfo/src/main/kotlin/com/ventouxlabs/netlens/feature/ipinfo/IpInfoViewModel.kt
  - feature/ipinfo/src/main/kotlin/com/ventouxlabs/netlens/feature/ipinfo/data/IpInfoRepository.kt
  - feature/ipinfo/src/main/kotlin/com/ventouxlabs/netlens/feature/ipinfo/data/IpInfoRepositoryImpl.kt
  - feature/ipinfo/src/main/kotlin/com/ventouxlabs/netlens/feature/ipinfo/di/IpInfoModule.kt
  - feature/ipinfo/src/main/kotlin/com/ventouxlabs/netlens/feature/ipinfo/model/IpInfoUiState.kt
---

## Decided
IP Info shows the public IPv6 address by asking IPinfo's IPv6-only server. The IPv4 result is shown first and does not wait for it. An answer is reused only on the network it was fetched on, so the two addresses always describe the same connection. The home-screen widget keeps asking for IPv4 only.

In the code: `IpInfoRepositoryImpl` uses `https://v6.ipinfo.io/json`; `ActiveNetwork` gives the network id for the cache.

## Tried and ruled out
- IPinfo's newer IPv6 server, which it recommends for new integrations (`v6.api.ipinfo.io`): it answers 403 without an account token, and a token cannot be shipped in an open source app.
- Asking the normal server over IPv6: `ipinfo.io` has no IPv6 address.

## Watch out
- IPinfo calls both servers the app uses legacy. If they stop working without a token, IP Info and the widget need another provider and a privacy policy change.
- A proxy can turn the IPv6 request into an IPv4 one, so an answer without an IPv6 address is thrown away.
