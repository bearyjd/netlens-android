# Roadmap run, December 22, 2026

From the [next-phase proposal](../backlog/next-phase-roadmap-proposal-2026-12-17.md), which is still
a proposal, not adopted; its progress table has each item's status. Nothing was released or tagged,
and nothing here was tried on a phone.

## Merged

Each had `build-and-test` and `release-build` green on the merged head.

| PR | Item | Change |
| --- | --- | --- |
| #364 | L1, partly | Shared "Not tested" string in `core:ui`, used by DNS Leak Test |
| #365 | competitive roadmap | Per-band Wi-Fi channel crowding card; 320 MHz width in the channel graph |
| #366 | competitive roadmap | Traceroute measuring rounds list other addresses that answer at a hop |
| #367 | X6 | "Start here" row on Home |

## Held

**L2 and L3, Port Scan and Wake-on-LAN from a saved device.** Blocking review findings remained
after two correction rounds, so there is no merge. The work is on the local branch
`feat/device-actions` (head `3d80dab1`, not pushed, worktree `~/.cache/netlens-wt/device-actions`).
The last round's notes record two blocking findings about the missing changelog entry, both
accepted. The text to add before merging:

> - Open Port Scan or Wake-on-LAN from a saved device. "Check ports" fills in the device's IP address
>   and "Wake" fills in its MAC address; nothing is scanned or sent until you tap the button on that
>   screen. "Wake" appears only when the device has a MAC address that can be woken. Save or undo
>   unsaved changes to the device first.
> - Wake-on-LAN links (`netlens://feature/wol?query=<MAC>`) can fill in a MAC address, and running a
>   Wake-on-LAN entry again from History now fills in its MAC address. Neither sends anything until
>   you tap Send. When a MAC address is filled in this way, the Quick Send form is shown above your
>   saved targets.

Also from the build notes: Port Scan does not limit targets to the local network (policy unchanged),
which L2 asked to confirm; and open PR #348 touches `WolScreen.kt`, so expect a small conflict.

## Not built

L4 (Wi-Fi RTT) adds a permission and a store disclosure, and the proposal gates it on survey users
asking. L5 (Live Update ping) has unverified eligibility and needs a device first.

## Review findings worth keeping

- **320 MHz centres:** AOSP puts the primary 160 MHz centre in `centerFreq0` and the 320 MHz centre
  in `centerFreq1`, unlike the public `ScanResult` documentation. The rater accepts either.
- **Channel graph:** wide networks are centred on the primary channel, so graph and card can
  disagree. Fixing it changes every width, so it is a separate task.
- **5 GHz 173 and 177:** the existing band filter does not treat them as 5 GHz; they are not rated.
- **Traceroute:** if a route gets shorter and a probe is lost, the destination can be listed under
  more than one hop across rounds (`withAnswers` in `MeasuringRound.kt`).
- **Home:** no test covers the offline half of the stale-suggestion reset, or `HomeScreen` passing
  the suggestion into `HomeContent`. Clearing or pruning History brings the LAN Scan row back.
- **L1:** near matches ("closed or filtered", the Cell Tower permission prompt, Monitor "No data")
  do not mean the same as the shared words and were left alone. No test asserts "Not tested" is
  absent after a finished DNS Leak result.
- `:feature:dnsleak:lintDebug` failed locally with two `MissingPermission` errors in
  `DnsLeakDetectorImpl.kt`, a file #364 does not touch; not compared against master.

## Open phone checks

- **Home (#367):** the row on Wi-Fi with no scan, offline, mobile data, VPN and Ethernet; no stale
  or flashed row after returning; large font, dark theme and TalkBack.
- **Wi-Fi card (#365):** plausible channels in each band, a 320 MHz router if available, layout at
  large font, TalkBack, and "Based on earlier results" after a failed refresh.
- **Traceroute (#366):** that the phone's ping header can be read (IPv4 and IPv6), a changing route,
  Stop during a long round, a passing VPN and one that answers probes itself, Copy and Share.
- **DNS Leak (#364):** "Not tested" before the first run.
- **If L2/L3 merges:** both buttons only fill fields; "Wake" hidden for unusable MACs; the link and
  History paths send nothing; a real machine wakes.
- Earlier checks listed in the [review handoff](unreleased-review-2026-12-07.md#open-checks-and-work)
  and the December 20 and 21 handoffs are unchanged by this run.

## Only the maintainer can do

- **v1.8.0:** choose the commit (Unreleased now runs through #367), then sign, confirm the
  certificate, tag and submit to F-Droid. See the
  [review handoff](unreleased-review-2026-12-07.md#remaining-release-steps).
- **Wording test (L1):** 3 to 5 people, before adding more shared words.
- **Open questions** in the proposal: none was answered in this run.
- **Target-37 matrix (X5):** see the [readiness notes](../backlog/android17-readiness-2026-12-22.md),
  including the compileSdk 36 choice.
- **16 KB check (N0):** load the arm64-v8a iperf library on a 16 KB device or image before the
  February 1, 2027 block.
