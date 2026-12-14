---
title: Verify a dependabot action bump by comparing its pinned SHA to the upstream tag
author: Bearyjd
date: 2026-12-14
branch: docs/dependabot-sweep-learning
cost: { minutes: 1, tokens: 10059 }
id: l-5697441d
scope: repo
status: active
src: agent
touches:
  - docs/backlog/competitive-feature-roadmap.md
  - docs/handoffs/unreleased-review-2026-12-07.md
---

## Decided
Workflow actions here are pinned by commit SHA with the tag in a trailing comment. To review a dependabot bump, read the one-line diff, then check that the new SHA is the tag's commit: `gh api repos/<org>/<repo>/commits/<tag> --jq .sha`. If it matches and CI is green, merge with `gh pr merge --merge --delete-branch`, because this repo's history uses merge commits. Do the PRs one at a time.

## Watch out
CI never runs a release action (such as softprops/action-gh-release); it only runs on a tag, so green checks do not exercise it. That is why the SHA comparison is the real check.
`mergeStateStatus` often reads UNKNOWN right after a push; the merge still works once checks are green.

In the code: .github/workflows (ci.yml, release.yml).
