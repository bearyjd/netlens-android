# Overnight handoff, December 14, 2026

Master is at `a2720bfe` with both CI jobs green. **v1.8.0 is not tagged and not published.** Nothing
was signed, released or submitted to another project.

## What you need to do

1. **Choose what 1.8.0 contains.** Pushing a `v*` tag also uploads to Google Play **production**.
   See [the choice and its trade-offs](unreleased-review-2026-12-07.md#before-tagging-choose-the-commit).
2. Decide whether the open license audit and permission matrix block 1.8.0, and check the channel
   disclosures (store description, F-Droid `NonFreeNet` text, Play Data safety). See
   [remaining release steps](unreleased-review-2026-12-07.md#remaining-release-steps).
3. Provide the signing environment and confirm the certificate SHA-256.
4. Tag v1.8.0. The `android-release` skill only tags an up-to-date `master`. If you chose
   `92ceb5b2`, don't run it from `master`: make the signed build and its checks on that commit by
   hand, then `git tag v1.8.0 92ceb5b2` and push the tag.
5. Fill in the tag's commit in the F-Droid recipe and submit
   [the merge request](../fdroid-mr-1.8.0.md). Without it the automatic F-Droid build is expected to
   fail.
6. Decide on the two open PRs below.

## Merged

| PR | Item | Change |
| --- | --- | --- |
| #280 | 1 | F-Droid iperf srclib override; APKs from two paths on one host are byte-identical |
| #278 | 2 | LAN Throughput added to the store description; privacy policy updated for it and Connection Diagnosis. The store description still does not mention Connection Diagnosis |
| #284 | 3 | Tests for the iperf notices and LAN throughput |
| #279 | 4 | **Static checks only**; neither device check ran (below) |
| #287 | 5 | Release-candidate docs |
| #288 | 6 | Feasibility spec for the later candidates |
| #290 | 6 | DNS response details, the candidate that needed no provider decision |
| #283 | added | Ping crash on a space in the address (#250) |
| #285 | added | Second check for a VPN that fakes ping replies (#236) |
| #282 | added | Wi-Fi scan freshness (roadmap 0092, tasks 0101-0104) |
| #281 | added | CSV diagnosis report (roadmap 0093) |

"Added" rows are roadmap work and bugs you added during the night.

## Open, for you

- **#289, traceroute hop addresses.** Found while writing the spec: the parser very likely takes a
  trailing colon or a reverse DNS name as the hop address on phones, and a router's name could reach
  `ipwho.is`. Not reproduced on a phone, and not something you asked for, so it is not merged.
- **#286, ping gaps (0091).** Built and green, but
  [the decision record](../etat-major/decisions/0091-ping-gap-recovery-evidence.md) says you
  postponed the feature. I offered it as merely "proposed", which was wrong. It now conflicts with
  master and needs CI again after the conflicts are resolved.

## Not done, and why

- **16 KB page-size load:** no emulator image or 16 KB phone. Static alignment checks passed.
- **Wi-Fi loss during a run:** the phone refused ADB and this machine has no `iperf3`. See the
  [feasibility spec](../superpowers/specs/2026-12-07-lan-throughput-feasibility.md#unattended-device-checks-december-14).
- **iperf license audit (file by file) and the local-network permission matrix:** still open.
- **Phone checks:** nothing merged overnight has run on a phone. That covers #281, #282 (task 0105),
  #283, #285 (against RethinkDNS; #236 is not shown to be solved) and #290. #280 also changed how the
  iperf library is built after the last phone run, so run LAN Throughput once on a phone.

## Worth knowing

- Robolectric downloads its Android jar from Maven Central during tests. That download failed twice
  in CI; one rerun passed each time.
- `/tmp` hit its quota with many Gradle worktrees; merged ones were removed.
- The review step inside the first workflow got no findings back from the review command. The PRs
  it produced were reviewed again before merging, which found real problems in several of them.
