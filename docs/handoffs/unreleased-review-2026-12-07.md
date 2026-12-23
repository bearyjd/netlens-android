# Unreleased review handoff — December 7, 2026

**Released:** v1.8.0 was tagged and published on December 23, 2026; see the
[release handoff](release-v1.8.0-2026-12-23.md). The rest of this page is the record from before the tag.

**Status on December 14, 2026: v1.8.0 (28) is a release candidate. It is not tagged and not
published.** The latest tag and GitHub release are **v1.7.0 (27)**. #277 set the version to 1.8.0
and dated the [changelog](../../CHANGELOG.md#180---2026-12-14) section.

## Before tagging: choose the commit

**Update, December 22, 2026:** the 1.8.0 notes now cover everything on master, the first choice in the
table below. Merging that change records the choice. The date in the changelog heading should match the
day the tag is made.

These merged to master after #277:

| PR | Change | Changelog |
| --- | --- | --- |
| #279 | Records the unattended LAN throughput device checks | none (docs) |
| #278 | LAN Throughput in the store description and privacy policy | none (docs and store copy) |
| #280 | F-Droid iperf srclib override, reproducible native build, NDK pin on `:app` | none (build) |
| #283 | Fixes the Ping and Latency Monitor crash on a space in the address (#250) | Unreleased |
| #285 | Second VPN check for made-up ping replies (Refs #236, still open; not tried against RethinkDNS) | Unreleased |
| #282 | Wi-Fi Analyzer scan freshness | Unreleased |
| #281 | CSV option for Connection Diagnosis reports | Unreleased |
| #284 | Tests for the iperf notices and LAN throughput, plus a CI step | none (tests) |
| #287, #288 | Release-candidate notes and the later-candidates spec | none (docs) |
| #290 | DNS response details | Unreleased |
| #289 | Traceroute reads hop addresses correctly and stops at the destination | Unreleased |
| #292 | CI check that loads the iperf library under 16 KB page-size emulation | none (CI) |
| #293 | Cleans Wi-Fi names in Wi-Fi Analyzer and the survey export | Unreleased |
| #294 | iperf license audit; adds the NetBSD notice to Open-source notices | Unreleased |
| #295 | Trailing-dot host names, Latency Monitor error, host kept across rotation | Unreleased |
| #296 | Traceroute errors and unreachable replies, and the made-up ping reply check | Unreleased |
| #297 | History shows saved traceroute hops | Unreleased |
| #298 | Cleans the Wi-Fi name in the home-screen widget | Unreleased |
| #299 | Latency Monitor says why a ping failed, and keeps the dialog's input on rotation | Unreleased |
| #300 | Trailing-dot names in TLS Inspector and at the length limit; survey names not split mid-character | Unreleased |
| #301 | Cleans text from servers and devices before display, copy and share | Unreleased |
| #302 | TLS Inspector warns when the certificate is not for the inspected name | Unreleased |
| #304 | History shows saved mDNS scans as services | Unreleased |
| #305 | Cleans the public IP lookup's provider and country text in the widget | Unreleased |

A `v1.8.0` tag on current master would ship every change marked Unreleased above while the changelog and the
store note call them unreleased. The maintainer has to choose one of these; neither is chosen:

| Choice | What it takes | Trade-off |
| --- | --- | --- |
| Include them: tag master | Move the Unreleased entries into `[1.8.0]`; rewrite `fastlane/metadata/android/en-US/changelogs/28.txt` within 500 characters (it is 423 now); in the [privacy policy](../PRIVACY_POLICY.md), change "after version 1.8.0" (CSV and the Traceroute VPN check) and "after version 1.7.0" (Ping VPN check) to "from version 1.8.0" | Ships all of them, the crash fix among them, none checked on a phone |
| Leave them out: tag `92ceb5b2`, the merge of #280 | Changelog and store note stay as they are (Unreleased is empty at that commit, version 1.8.0 (28), CI passed). On master, change the policy's "after version 1.7.0" (Ping VPN check) to "after version 1.8.0", since 1.8.0 would not send those pings | Keeps the #250 crash in 1.8.0, has none of the other changes (the NetBSD notice among them), and lacks the #284 tests. The rest waits for a later version code |

Whatever is tagged must contain #280, which the proposed F-Droid build entry depends on. That rules
out #277's own merge (`47f3af74`). CHANGELOG.md also has no `[1.8.0]` comparison link yet, and its
`[Unreleased]` link still starts at v1.7.0.

## Remaining release steps

None of these is done.

1. Make the choice above and confirm CI is green on that commit.
2. Check the channel disclosures against the chosen commit, as [RELEASING.md](../RELEASING.md) asks:
   store description, F-Droid `NonFreeNet` text (it does not list `www.google.com`, which Connection
   Diagnosis contacts on request) and the Play Data safety form. The store description does not
   mention Connection Diagnosis.
3. Make a signed local build and run `python3 tools/check_release_notes.py --tag v1.8.0`
   (see [RELEASING.md](../RELEASING.md)).
4. The maintainer confirms the signing certificate SHA-256 of the signed APK. The F-Droid recipe
   allows `8fdfc928f8f04c6fbca94d4712a599570b5262b71897f4f576f090aa086ae2b4`.
5. Tag `v1.8.0` and push the tag. This runs the Release workflow, which publishes the GitHub release
   and then uploads to Google Play **production** automatically.
6. Put the output of `git rev-list -n 1 v1.8.0` in place of `REPLACE_WITH_THE_V1.8.0_TAG_COMMIT` in
   [`fdroid/com.ventouxlabs.netlens.yml`](../../fdroid/com.ventouxlabs.netlens.yml).
7. Submit the [F-Droid merge request](../fdroid-mr-1.8.0.md) to fdroiddata. **Not submitted.**
   Without it the automatic F-Droid build of 1.8.0 is expected to fail.
8. Verify F-Droid: the build and its reproducibility against the published FOSS APK, then the
   package listing.

## Open checks and work

None of these has been decided as blocking 1.8.0 or deferred; the maintainer decides before tagging.

- **LAN throughput release gates:** the Android local-network permission matrix. The
  [license audit](../iperf-license-audit.md) is done (#294); it leaves the `timer.c` credit line and
  the NDK startup-object notices for the maintainer to judge.
- **LAN throughput:** loading on a 16 KB-page phone (only the x86_64 library has loaded, under
  emulation) and Wi-Fi loss through the app. See the
  [feasibility spec](../superpowers/specs/2026-12-07-lan-throughput-feasibility.md#unattended-device-checks-december-14).
- **Phone checks for later merges:** Wi-Fi scan freshness (#282,
  [task 0105](../etat-major/tasks/netlens/0105-verify-refresh-feedback-on-a-phone.md)), the CSV share
  and layout (#281), the address-field crash fix and URL keyboard (#283), and the VPN ping check
  against RethinkDNS (#285). Also the DNS details view with Copy and Share (#290), and one LAN
  Throughput run on a build that contains #280. A full trace on a phone (#289, #296),
  including an unknown host; the Wi-Fi screens (#293); a trailing-dot name, the Latency Monitor
  error and rotation at the permission prompt (#295); a saved trace in History (#297); and the
  placed widget (#298).
- **Phone check for #302:** the name matching is Android's own and no test here runs it. A normal
  site must show no warning, and `wrong.host.badssl.com` must show one.
- **Phone checks for #299, #300 and #301:** the Latency Monitor with an unresolvable name and across
  rotation; WHOIS from a trailing-dot TLS result; and copy and share from the tools #301 lists.
- **PR #286** (Ping gap and recovery labels, feature 0091) is open and deliberately unmerged: the
  [decision record](../etat-major/decisions/0091-ping-gap-recovery-evidence.md) says postponed.

The review table below is the order the 1.8.0 feature work was reviewed in. Saved Ping and DNS
targets shipped in v1.7.0. Saved Traceroute and TLS targets and saved-scan evidence (schema v21)
merged after that tag; LAN comparison, alert history (schema v22), swipe-to-scan, Connection
Diagnosis and Wi-Fi survey comparison merged in #251. See the
[roadmap](../backlog/competitive-feature-roadmap.md#release-readiness) for planned work.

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
records the LAN Throughput spike and device checks; the feature
is in the 1.8.0 candidate and has not shipped.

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

### Pixel 10 Pro Fold pass, December 11

The current branch was built under the test package `com.ventouxlabs.netlens.phonecheck` and
updated in place over the earlier v22 copy of the debug data. The release app and the
`netlens.debug` app were not touched; `netlens.debug` uses a different signing key, so it
cannot be updated in place and was not replaced.

Verified on the cover display, notifications denied, with a logcat check that found no crash:

- Connection Diagnosis opens without running anything. The endpoint is shown first, DNS and TLS
  are reported separately, the preview has no IP addresses or Wi-Fi names, and Copy works.
- A short swipe and a vertical drag on the LAN suggestion do nothing; a full swipe fills the
  range and starts one scan.
- Alert history records new devices with notifications denied. A row opens its device, deleting
  the device removes its alert, and a rescan adds no duplicate rows.
- With the VPN on, saved scans have no network record and the comparison says why. With the VPN
  off, two scans of the same Wi-Fi show the weak-network confirmation, then results. Rotating
  keeps the picker selection, and after rotating with results showing, the confirmation is
  asked again.
- Saved TLS (`cloudflare.com`, port 8443) and Traceroute targets fill their fields and wait for
  an explicit run. The TLS target survived Clear all history. Test targets were removed.

### Pixel 8 Pro Wi-Fi survey pass, December 13

The same test package was freshly installed on a Pixel 8 Pro that stayed in one place. Walk A
captured `spot-one`, `spot-two` and a second `spot-one`; walk B captured `spot-one` and
`spot-two`. Comparing them skipped the repeated name ("1 repeated spot name skipped") and showed
`spot-two` as -55 to -55 dBm (+0 dB) with "Same access point recorded". The first picker
selection survived rotation, and the results reloaded after rotating with them showing. No
NetLens crash appeared in logcat.

### Pixel 10 Pro Fold fold check, December 13

With the LAN Saved-scan comparison picker open and the first scan chosen, folding closed and
unfolding each kept the selection, and rotating on the inner display did too. No NetLens crash
appeared in logcat. One earlier unfold, after the picker had been open for over an hour, lost the
selection and did not reproduce on two repeats. The process had not been killed, so it was not
process death; the cause is undetermined. If it recurs, check whether it follows a long
background period before treating it as a bug. The Wi-Fi survey picker was not folded, and the
weak-network confirmation was not checked across a fold, which needs the VPN off.

### Connection Diagnosis with no default network, December 13

On the Fold, with airplane mode, Wi-Fi and Tailscale all off, both the passive check and the
endpoint check reported "Android reported no default network for NetLens. Connect to a network
and check again." Neither claimed a DNS or TLS failure, and the preview matched the screen with
no IP addresses or Wi-Fi names. With only airplane mode on, Tailscale kept a validated VPN network
up with no underlying network, so the app reported "Android reports internet access" for it. That
matches what Android reported, but the inconclusive result only appears once the VPN is off too.

A sign-in network could not be simulated. Pointing the Fold's captive-portal check at a local
redirecting server had no effect on this Android build, which kept the Wi-Fi network validated
and never probed the server. The settings were restored to their defaults.

### Connection Diagnosis on a sign-in network, December 13

The Fold joined a guest network with a click-through portal (OpenWrt Nodogsplash). Android
preferred cellular over the unvalidated Wi-Fi, so the app's default network was cellular and the
check correctly reported no portal; mobile data had to be off for the portal network to be the
default. Before signing in, the passive check reported Wi-Fi, "Android has not confirmed internet
access" and "Android detected a sign-in portal". The endpoint check reported DNS resolved but a
secure connection that could not be verified. After tapping Continue on the portal, it reported
"Android reports internet access" and "No sign-in portal reported", and the endpoint check reported
DNS resolved and a verified secure connection. The preview matched the screen, with no IP addresses
or Wi-Fi names. Mobile data, the home Wi-Fi network and the VPN were restored afterwards.

### Pixel 10 Pro Fold mesh-node walk, December 13

The test package `com.ventouxlabs.netlens.phonecheck` on the Fold, joined to the three-node
`crayon-mesh` network (switched from `home-5g` by hand, since a single-AP network cannot roam),
driven over wireless ADB while carried between rooms. The existing walk A, `e2e-walk-a`, has
`spot-one` at -60 dBm on AP `d6:32`, channel 37. In a new walk B, `bedroom` captured -24 dBm over 8
readings on channel 9, AP `d6:29`. The phone stayed on that AP at -61 dBm and a 48 Mbps link for
about 30 seconds after arriving in the living room, then roamed. `spot-one` there captured -23 dBm
on channel 40, AP `db:98`, and the survey marked "Different access point from the previous capture".

Comparing walk A with walk B showed `spot-one` as -60 → -23 dBm (+37 dB) with "Different access
points recorded", and "1 spot name appeared in only one survey" for `bedroom`. That closes the open
item: a change marker and a non-zero delta both appear from a real walk. Two cautions. Walk A's spot
was captured on another day at an unrecorded place, so +37 dB is not a like-for-like change; the
screen's own warning that names are matched by assumption applies. And `d6:29` (2.4 GHz) and `d6:32`
(5/6 GHz) are two radios of one node with different BSSIDs; whether a band change on the same node
reads as a different access point was not tested. The Fold's screen timeout, wireless ADB and the
`home-5g` connection need restoring after this kind of run; the two test surveys stay in the app.

The "Address changed" group cannot appear from a real scan on this phone: Android hides
MAC addresses from apps, so scanned devices show "MAC unknown". It is covered by the comparison unit
tests and by `SavedScanComparisonResultsTest`, which renders seeded saved scans and asserts the group
and its address pair, and that a randomized MAC is not reported as a change. A Traceroute to `1.1.1.1` over the
VPN showed several late hops answering from the destination; that was not investigated. The
iPerf3 runtime harness and the `LAN Throughput` screen were run on phones; see the feasibility spec.

For both comparison pickers, rotate or fold the phone after choosing the first item and again
after choosing the second. The selections should survive. LAN Scan must still ask again before
showing results for a weak network match after recreation; it does not persist that confirmation.

### Pixel 8 Pro release-candidate pass, December 23

A FOSS debug build of `6ee3401d`, installed as `com.ventouxlabs.netlens.phonecheck8` on Android API 37,
on Wi-Fi without a VPN. No crash was logged for the test app.

- **Wake-on-LAN:** a MAC typed in Quick Send and in the add-target window stayed in order. A packet for
  a made-up MAC was sent to a subnet broadcast address, and Re-run from History restored both. A later
  link reset the broadcast address, and a `broadcast` value in a link was ignored.
- **Requests from other apps:** a Navigation URI on a cold start, and Navigation destination ids in
  the extras on a cold start and while running, all opened Home. The same requests were not tried on an
  older build for comparison. A misleading HTTP Tester link and a malformed Ping link left the field empty.
- **Share:** a URL kept only its host and port, and nothing ran until Run.
- **Traceroute and Ping:** a trace to the router stopped at one hop, and one measuring round worked. A
  shared loopback ping got four replies.
- **Wi-Fi Analyzer:** the crowding card in the 5 GHz band, and the network CSV preview.
- **LAN Scan:** two full /24 scans found 41 devices each and could be compared after the weak-network
  confirmation. Scans of part of the subnet cannot be compared, by design, but the message does not
  give that as the reason.
- **Devices and Diagnosis:** "Check ports" only filled in the address. The summary and CSV previews
  opened.

Not tried: folding, the widget, VPNs, Play billing, "Wake" from a saved device (this phone hides MAC
addresses), the "What changed" card (it needs a verified network), TalkBack, large fonts and
the signed release build. The Wake-on-LAN target edit fix (#373) merged after this pass and was not
tried on a phone.

TLS Inspector shows the platform's raw trust error for a self-signed router certificate, with no
certificate details. 1.7.0 has the same code path, so this is not a regression.

### Saved Traceroute and TLS targets

These checks passed on December 11 (see the Pixel 10 Pro Fold pass above). Repeat them for any
later change to saved targets.

Use the debug app and test targets. Save a named target from a finished trace and from a
successful TLS inspection on a non-default port. Reopen each from its tool's toolbar and
verify that the saved host and, for TLS, the port fill in. Confirm the tool waits for **Trace**
or **Inspect** before running. Clear the debug app's History and reopen both targets to verify
they are still available. Remove the test targets from their saved lists.
