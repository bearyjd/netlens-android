---
title: Audit tag versions and store notes separately from the unreleased roadmap
author: Bearyjd
date: 2026-12-07
branch: feat/scan-snapshot-evidence
id: l-720389c3
scope: repo
status: active
src: agent
touches:
  - CHANGELOG.md
  - docs/RELEASING.md
  - docs/backlog/competitive-feature-roadmap.md
---

## Decided
Use version tags and their gradle.properties versionCode as the release ledger. CHANGELOG.md covers dated releases and local Unreleased changes; fastlane notes are version-code keyed and capped at 500 characters. The roadmap distinguishes merged, locally implemented, device-verified and planned work.

## Tried and ruled out
The repo's historical fdroid/ files and old handoffs do not indicate live F-Droid availability. Use the live package page and its linked fdroiddata metadata when updating release docs.

## Watch out
v1.3.8 was missing from both changelogs even though its tag and public release existed. Verify tag, Markdown heading, release link and Fastlane note as a set. v1.7.0 contains saved Ping/DNS, but not the post-tag Traceroute/TLS or saved-scan evidence work.
