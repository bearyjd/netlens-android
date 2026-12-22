# Handoff index

Read this page to choose the right on-demand context; it is not a running history.
For current product priorities and release readiness, see the [feature roadmap](backlog/competitive-feature-roadmap.md).

- **Latest release (v1.7.0):** [release handoff](handoffs/release-v1.7.0-2026-12-05.md) records publication, F-Droid status, and open issues.
- **v1.8.0 release candidate (not tagged, not published):** [review handoff](handoffs/unreleased-review-2026-12-07.md) records the commit choice to make before tagging, the remaining release steps (signed build, certificate SHA-256 confirmation, tag, F-Droid submission and verification), open device checks, and earlier local verification.
- **Overnight run, December 14:** [handoff](handoffs/overnight-2026-12-14.md) lists what merged, the two open PRs and what 1.8.0 still needs.
- **Roadmap run, December 16:** [handoff](handoffs/roadmap-run-2026-12-16.md) lists the six PRs merged after the overnight run, the review findings, and what is still open (outage context, phone checks, release steps).
- **Next-phase run, December 18:** [handoff](handoffs/n1-n3-2026-12-18.md) lists N1 to N3 (permission gate, Diagnosis verdict, host chips), the open device checks, and the traps found.
- **Watch by identity, December 19:** [handoff](handoffs/watch-by-identity-2026-12-19.md) records how "Watch this network" works without a readable gateway MAC (certificate-key identity), the owner sign-off on the background handshake, the spike result, and what is unmeasured.
- **Android 17 readiness (X5 desk spike, December 22):** [readiness notes](backlog/android17-readiness-2026-12-22.md) list the local-network surface, the compileSdk 36 blocker (Paparazzi), two pre-existing lint errors, and the device matrix still to run.
- **Roadmap run, December 22:** [handoff](handoffs/roadmap-run-2026-12-22.md) lists the four PRs merged (#364 to #367), the held Port Scan and Wake-on-LAN entry points, open phone checks and what only the maintainer can do.
- **Device inventory and identification:** [v1.4.0 release handoff](handoffs/release-v1.4.0-2026-10-21.md) records the unscoped follow-ups from that release.
- **Widget 4x2/device rendering:** [device-forensics handoff](handoffs/widget-4x2-device-forensics-2026-09-13.md) records the device-only Glance constraints, chip limit, calibration, and verification command. The widget task was closed after that handoff.
- **Past releases and engineering sessions:** [session-handoff archive](archive/session-handoff-2026-09-06.md). Consult this for a previous release, PR, baseline-profile, security-audit, or device-fingerprinting decision.
- **Completed, rejected, and deferred agent-work items:** [roadmap archive](archive/agent-roadmap-2026-09-13.md). Consult this before reopening a prior testing, Robolectric, fixture, or security proposal.

When a task is finished, put durable operational guidance in its owning document and archive a dated handoff rather than extending this index.
- **Watch baseline and grouped alerts, December 19:** [handoff](handoffs/watch-baseline-grouped-alerts-2026-12-19.md) records why the first sweep of a watched network is a silent baseline (derived from sightings, no migration), the one-notification-per-scan change, and what is device-only.
