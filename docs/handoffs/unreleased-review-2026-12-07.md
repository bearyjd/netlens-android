# Unreleased review handoff — December 7, 2026

The latest tagged release is **v1.7.0 (27)**. Its tag includes saved Ping and DNS targets.
Saved Traceroute and TLS targets and saved-scan evidence (schema v21) merged after that tag.
LAN comparison, alert history, swipe-to-scan, Connection Diagnosis and Wi-Fi survey comparison
are still local. See the [changelog](../../CHANGELOG.md#unreleased) for user-facing notes and the
[roadmap](../backlog/competitive-feature-roadmap.md#release-readiness) for planned work.
The unreleased changes have no assigned release number or date.

## Suggested review order

| Slice | Main areas | Check before merging |
| --- | --- | --- |
| LAN Scan | `feature:lanscan`, snapshot comparison in `core:scan` | Weak-key comparisons need confirmation; unknown, duplicate and incomplete evidence stays tentative. Swipe must recheck the suggested range and leave manual entries alone. |
| Device alert history | `core:data` v22 migration and exported schema, `core:scan` event recording, `feature:devices` history UI | History records attempts even with notifications denied. Merges retarget alerts, and delete or clear removes them. |
| Connection Diagnosis | `core:network`, `feature:diagnosis`, app navigation | Opening the tool sends nothing. The disclosed endpoint check is explicit, keeps DNS and TLS separate, and doesn't retry on a different network. Copy and Share use the previewed text without local IPs or Wi-Fi names. |
| Wi-Fi Coverage | `feature:wifi`, transactional reads in `WifiSurveyDao` | Compare only completed walks, skip duplicate names, and don't infer roaming through a gap in recorded APs. No new schema for this slice. |
| Documentation and release gate | README, changelog, Fastlane notes, workflow validator | Keep the v1.7.0 boundary; the validator must run before tagging and before signed builds. Don't prepare the next version-code note until its contents are chosen. |

The existing worktree also contains local Paseo, Claude, and Trail configuration edits. Review
and stage paths deliberately; don't sweep them into product changes. The
[iPerf3 feasibility note](../superpowers/specs/2026-12-07-lan-throughput-feasibility.md)
is a prototype proposal, not a shipped feature.

## Local verification

- All three Gradle unit-test tasks and the standard FOSS debug APK build passed. The debug APK
  uses `com.ventouxlabs.netlens.debug`; it is not the separate phone-check package.
- FOSS and Google Play release APKs and AABs built unsigned, including R8 and release lint.
  The initial parallel run ran out of heap in Wi-Fi release lint; the serial retry passed
  at the same configured heap (`--no-parallel --max-workers=1`), without a project change.
- All 10 Python tooling tests passed. The release-notes validator accepted the current release
  and all 27 historical tag/version-code pairs. No changes were staged, tagged, or published.
- After the comparison selection changes, both feature test suites and the FOSS debug APK
  build passed again. The subsequent Compose restoration tests verify that selected IDs survive,
  Wi-Fi results reload, and weak LAN matches require confirmation again. Physical rotation and
  folding still need the device check below.
- Compose pointer tests verify that tapping or completing a swipe on the LAN suggestion calls
  Start exactly once. A cancelled, short, or vertical drag does not start a scan; the suggestion
  is hidden when the custom range is populated.
- Connection Diagnosis interaction tests verify that opening the screen or running the passive check
  does not start the optional probe. Copy and Share use the exact previewed report even when new
  results arrive while it is open. Copy remains available without Share entitlement.
- Device alert tests verify that an alert opens the surviving device after a merge and that a
  pending alert lookup cannot override a later alert tap or manual device selection.

## Device verification

A separate test app on the Pixel loaded a copy of the v21 debug database and migrated it to v22.
The integrity check passed, all 45 previous scan, inventory, and device rows matched, and new
alert history was empty. This was not an in-place package upgrade: the installed debug app
uses a different signing key. Don't uninstall it to get around the mismatch.

Still to verify on the phone: [LAN comparison, alerts and swipe](../superpowers/specs/2026-12-06-inventory-changes-design.md#combined-phone-check-debug-app-only),
[diagnosis and report sharing](../backlog/competitive-feature-roadmap.md#guided-diagnosis-verification),
and two saved Wi-Fi walks with repeated names and an AP change. The iPerf3 runtime harness,
device routing and cancellation are separate follow-up work.

For both comparison pickers, rotate or fold the phone after choosing the first item and again
after choosing the second. The selections should survive. LAN Scan must still ask again before
showing results for a weak network match after recreation; it does not persist that confirmation.

### Saved Traceroute and TLS targets

Use the debug app and test targets. Save a named target from a finished trace and from a
successful TLS inspection on a non-default port. Reopen each from its tool's toolbar and
verify that the saved host and, for TLS, the port fill in. Confirm the tool waits for **Trace**
or **Inspect** before running. Clear the debug app's History and reopen both targets to verify
they are still available. Remove the test targets from their saved lists.
