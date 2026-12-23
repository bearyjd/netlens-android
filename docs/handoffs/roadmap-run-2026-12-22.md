# Roadmap run, December 22, 2026

From the [next-phase proposal](../backlog/next-phase-roadmap-proposal-2026-12-17.md), which is still
a proposal, not adopted; its progress table has each item's status. Nothing was released or tagged,
and nothing in the five PRs below was tried on a phone.

## Merged

Each had `build-and-test` and `release-build` green on the merged head.

| PR | Item | Change |
| --- | --- | --- |
| #364 | L1, partly | Shared "Not tested" string in `core:ui`, used by DNS Leak Test |
| #365 | competitive roadmap | Per-band Wi-Fi channel crowding card; 320 MHz width in the channel graph |
| #366 | competitive roadmap | Traceroute measuring rounds list other addresses that answer at a hop |
| #367 | X6 | "Start here" row on Home |
| #368 | L2, L3 | "Check ports" and "Wake" on a saved device; a MAC query for Wake-on-LAN links and History |

Contributor PR #348 (MAC address typing in Wake-on-LAN printed characters in reverse order) was
also merged, before #368, with both checks green. Its description reports a test on a device. Its
changelog entry and typing tests (`MacTypingTest`) came in the follow-up below.

## Port check and Wake from a device (#368)

The adversarial review ran before `master` (with #348) was merged into the branch, so it did not
cover the combined `WolScreen.kt`. CI passed on the merged head. A follow-up PR closed the three minor findings:

- `SavedItemNavigationTest` covers Devices to Port Scan and Wake-on-LAN, and History to Wake-on-LAN,
  through the real nav host.
- The unsaved-edit guard is tested through every field.
- "Re-run" on a Wake-on-LAN History entry also restores the recorded broadcast address. The port is
  not recorded in History, so the form keeps the default, 9. A link cannot set the broadcast address.

Older behaviour, not changed: the add and edit dialog for a saved Wake-on-LAN target has no
broadcast or port field and saves whatever the Quick Send form holds, so editing a target's name can
replace its broadcast address and port.

Port Scan does not limit targets to the local network. L2 asked to confirm this; the policy is
unchanged, and the new action passes the saved device's IP address and waits for a tap. L3 depends
on the Android 17 permission matrix (UDP broadcast), which has not been run.

## Not built

L4 (Wi-Fi RTT) adds a permission and a store disclosure, and the proposal gates it on survey users
asking. L5 (Live Update ping) has unverified eligibility and needs a device first.

## Review findings worth keeping

- **320 MHz centres:** AOSP puts the primary 160 MHz centre in `centerFreq0` and the 320 MHz centre
  in `centerFreq1`, unlike the public `ScanResult` documentation. The rater accepts either.
- **Channel graph:** wide networks are centred on the primary channel, so graph and card can
  disagree. Fixed in #381.
- **5 GHz 173 and 177:** the existing band filter ends at 5850 MHz, so a network whose primary channel
  is 173 or 177 is left out of the 5 GHz rating. Channels it covers can then be listed under "No
  networks seen", which is misleading. Fixed in #381.
- **Traceroute:** if a route gets shorter and a probe is lost, the destination can be listed under
  more than one hop across rounds (`withAnswers` in `MeasuringRound.kt`). Fixed in #380.
- **Home:** no test covers the offline half of the stale-suggestion reset, or `HomeScreen` passing
  the suggestion into `HomeContent`. Clearing or pruning History brings the LAN Scan row back.
- **L1:** near matches ("closed or filtered", the Cell Tower permission prompt, Monitor "No data")
  do not mean the same as the shared words and were left alone. No test asserts "Not tested" is
  absent after a finished DNS Leak result.
- `:feature:dnsleak:lintDebug` failed locally with two `MissingPermission` errors in
  `DnsLeakDetectorImpl.kt`, a file #364 does not touch; not compared against master.

## Open phone checks

Some of these were covered on December 23; see the
[Pixel 8 Pro pass](unreleased-review-2026-12-07.md#pixel-8-pro-release-candidate-pass-december-23).

- **Home (#367):** the row on Wi-Fi with no scan, offline, mobile data, VPN and Ethernet; no stale
  or flashed row after returning, and the row back after clearing LAN Scan History; large font, dark theme and TalkBack.
- **Wi-Fi card (#365):** plausible channels in each band, a 320 MHz router if available, layout at
  large font, TalkBack, "Based on earlier results" after a failed refresh, and whether the graph and
  card agree for wide networks.
- **Traceroute (#366):** that the phone's ping header can be read (IPv4 and IPv6), a changing route,
  Stop, a new trace or a saved target during a long round, a passing VPN and one that answers probes
  itself, large font, TalkBack, Copy and Share.
- **DNS Leak (#364):** "Not tested" before the first run.
- **Device actions (#368):** "Check ports" and "Wake" open the right screen filled in, start
  nothing, and Back returns to the same device sheet. "Wake" is hidden for a missing, multicast,
  broadcast or all-zero MAC, and a real machine wakes after Send, including one re-run from History
  with a subnet broadcast address. The unsaved-changes hint and
  disabled buttons at large font and with TalkBack. A `netlens://feature/wol?query=<MAC>` link with
  the screen open and scrolled down brings the filled form into view; a broadcast or malformed MAC
  leaves the field empty. History "Re-run" fills the MAC and broadcast address and sends nothing. An edited prefilled
  MAC survives rotation and process death.
- Earlier checks listed in the [review handoff](unreleased-review-2026-12-07.md#open-checks-and-work)
  and the December 20 and 21 handoffs are unchanged by this run.

## Only the maintainer can do

- **v1.8.0:** choose the commit (Unreleased now runs through #368), then sign, confirm the
  certificate, tag and submit to F-Droid. See the
  [review handoff](unreleased-review-2026-12-07.md#remaining-release-steps).
- **Wording test (L1):** 3 to 5 people, before adding more shared words.
- **Open questions** in the proposal: none was answered in this run.
- **Target-37 matrix (X5):** see the [readiness notes](../backlog/android17-readiness-2026-12-22.md),
  including the compileSdk 36 choice.
- **16 KB check (N0):** load the arm64-v8a iperf library on a 16 KB device or image before the
  February 1, 2027 block. Done on December 23 in QEMU (#383), not on a phone.
