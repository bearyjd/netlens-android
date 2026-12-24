---
title: DNS over HTTPS reuses the DNS resolver setting and ships no server list
author: Bearyjd
date: 2026-12-24
branch: feat/dns-over-https
id: l-917f1455
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - README.md
  - app/src/main/kotlin/com/ventouxlabs/netlens/ui/settings/SettingsScreen.kt
  - app/src/main/kotlin/com/ventouxlabs/netlens/ui/settings/SettingsViewModel.kt
  - app/src/main/res/values/strings.xml
  - core/data/src/main/kotlin/com/ventouxlabs/netlens/core/data/preferences/UserPreferencesRepository.kt
  - core/data/src/test/kotlin/com/ventouxlabs/netlens/core/data/preferences/UserPreferencesRepositoryTest.kt
  - docs/PRIVACY_POLICY.md
  - feature/dns/build.gradle.kts
  - feature/dns/src/main/kotlin/com/ventouxlabs/netlens/feature/dns/engine/DnsResolverImpl.kt
---

## Decided
- The existing DNS resolver setting also takes an https:// address. Saved queries and History reruns already follow that setting, so a name looked up over HTTPS is not later rerun over plain DNS by a screen that lost the choice, and no database or saved-query change was needed.
- No built-in providers: each one would need disclosing in the privacy policy and store text. The user types the address.
- Private addresses are allowed, as they are for a plain DNS server, because a home resolver is a normal choice. Redirects are refused.
- Results and errors show only scheme, host and port: the path can hold a personal account ID and results are shared.

## Tried and ruled out
- The CIO engine the other tools use: it has no HTTP/2, which RFC 8484 recommends and some DNS over HTTPS servers require. OkHttp got replies from Cloudflare, Google and Quad9.

## Watch out
- Ktor's timeout messages quote the full URL, so they are replaced before they reach a result.
- A failed query over HTTPS must stay failed. Never fall back to plain DNS.

In the code: DohClient.kt and DnsResolverImpl.kt in feature/dns, DohUrl.kt in core/data.
