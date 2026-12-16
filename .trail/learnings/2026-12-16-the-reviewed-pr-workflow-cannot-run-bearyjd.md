---
title: The reviewed-pr workflow cannot run on this Gradle repo; review and merge by hand
author: Bearyjd
date: 2026-12-16
branch: master
cost: { minutes: 87, tokens: 172447 }
id: l-1bd0962f
scope: repo
status: active
src: agent
---

## Decided
Review each PR with two independent reviewers (different lenses), fix real findings on the branch, and merge only with `gh pr merge --match-head-commit <sha>` after both CI jobs (build-and-test, release-build) are green on that exact head.
Mutate the new checks in a throwaway clone to see whether the tests fail; this found real gaps in #308 and #313.

## Tried and ruled out
The `reviewed-pr` workflow: its script hardcodes `npm run typecheck`, `npm test` and `npm pack --dry-run`, opens a new PR and says "Do NOT merge", so all four runs stopped at the implement step. Its review step also returned no findings text.

## Watch out
- A wait loop that breaks on `SUCCESS` sees the first job finish before `release-build` reports; wait for two successes.
- #308 was merged under the user's login before any independent review; check `gh pr view --json state` before reviewing a PR you think is open.
- Agents clone to sibling directories of the checkout; the main checkout has unrelated uncommitted files, so never build there.

In the code: `.claude/workflows` reviewed-pr script (npm commands); follow-ups #314 and #315.
