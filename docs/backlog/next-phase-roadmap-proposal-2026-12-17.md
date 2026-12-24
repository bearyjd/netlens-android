> **Status: proposal, not adopted.** Produced on 2026-12-17 by a research and UX-study workflow and an adversarial review. Reddit and Play review sentiment could not be read, tap counts come from reading the code, and effort labels are estimates. Nothing here is committed to; the maintainer's answers to the open questions decide scope.

> **Progress as of 2026-12-23.** Merged means merged to master. Everything marked merged below shipped in v1.8.0, and phone checks cover only what a PR or [handoff](../handoffs/) records.
>
> | Item | Status | Left over |
> | --- | --- | --- |
> | N0 16 KB | Done December 23: static alignment passed, CI loads the x86_64 library under 16 KB page-size emulation (#292), and the published 1.8.0 APK's arm64-v8a libraries load on a 16 KB arm64 kernel in QEMU, where iperf also runs | A run on a 16 KB phone would be extra assurance |
> | N1 permission gate | Merged (#330, #332) | |
> | N2 Diagnosis verdict | Merged (#333, #334) | The report was not merged into one dialog with a format toggle |
> | N3 quick paths | Merged: host chips (#335 to #338), Paste (#352), Open and run, History rerun and Ping handoffs (#353), host as save name (#354) | Phone check of Paste in every tool, and of autostart in DNS, TLS and Traceroute (Ping autostart was [tried on a Pixel 8 Pro](../handoffs/pixel-watch-host-shortcuts-2026-12-21.md)) |
> | N4 one-toggle Watch | Merged: run status (#340), certificate identity (#342 to #345), quiet first sweep and one notification per run (#347), verification status (#349), re-watch (#350), first toggle (#351) | Doze timing, a real router swap or certificate change |
> | X1 shortcuts and tile | Merged (#355, fix #356); tried on a Pixel 8 Pro | A second launcher |
> | X2 Send to NetLens | Merged (#357 to #359); a shared page and a Ping run were [tried on a Pixel 8 Pro](../handoffs/share-preview-2026-12-21.md) | Other browsers, DNS, TLS, Traceroute and WHOIS runs, the GPlay build |
> | X3 What changed and summary | Merged (#360, #361). No gateway, DNS or channel diffs, and no include-IPs toggle | Phone and TalkBack check |
> | X4 Wi-Fi export | Merged (#362). Devices already had a custom name field, so no alias work | Phone check |
> | X5 Android 17 | Desk part (#363), Pixel results (#388) and the blocked-access notice (#389 to #391): [readiness notes](android17-readiness-2026-12-22.md) | Device matrix on a target-37 build, Certificate Transparency check, compileSdk 36 blocker (Paparazzi) |
> | X6 Start here | Merged (#367) | Phone check |
> | L1 result words | Partly done (#364): one shared word, "Not tested", used by one screen | The other three labels, and the check with 3 to 5 people |
> | L2 port check, L3 Wake-on-LAN from a device | Merged (#368): see the [December 22 handoff](../handoffs/roadmap-run-2026-12-22.md) | Phone check, the Android 17 permission matrix for the broadcast. Port Scan does not limit targets to the local network |
> | L4 Wi-Fi RTT | Not started | |
> | L5 Live Update ping | Not started | |

# NetLens next-phase roadmap proposal (drafted 2026-12-17, reviewed adversarially)

## Thesis (working hypothesis, not validated by user research)

NetLens may serve best a "household IT person": someone asked "why is the internet bad?" who needs a quick answer and proof to hand to an ISP, a family member or a host. They also want a LAN inventory that keeps watching without a subscription. This persona is an assumption. No user study or review data backs it (see "Not evidenced").

Competitors split into two camps. Fing gates continuous monitoring, alerts, timeline and open-port finder behind Premium. It requires an account on every tier, and real monitoring needs an always-on Desktop or Agent (https://www.fing.com/pricing/, https://www.fing.com/?p=996, https://www.fing.com/news/network-monitoring-features/). The open-source tools are narrower: Vernet's listing has no traceroute (https://f-droid.org/packages/org.fsociety.vernet/), and the WiFiAnalyzer README does not mention LAN scanning (https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer).

NetLens already has the breadth. The hypothesis is that the gap is friction, based on the own code audit: forced permission prompts, prefill-only handoffs, a dead-end Diagnosis screen, a two-step watch setup. The next phase turns existing engines into short paths ("one tap to a verdict, one tap to a next step, one tap to share"), fixes date-critical platform items, and prepares for Android 17 local-network enforcement. It adds no network destination.

## Evidence

1. Fing free tier: 3 manual scans/day. Premium gates monitoring, alerts, timeline and open-port finder. All tiers need an account. https://www.fing.com/pricing/, https://www.fing.com/?p=996. Confidence: medium on prices (older pages disagree), high on gating and account. This plan quotes no prices.
2. Fing 24/7 monitoring needs Agent or Desktop hardware. https://www.fing.com/news/network-monitoring-features/. High. Implication: phone-side watching is a limited but real account-free alternative, and must be honest about limits.
3. Vernet: Apache-2.0, active, graded health report with numbered fix steps, no traceroute listed. https://f-droid.org/packages/org.fsociety.vernet/. High. Its "may contain ads" Play claim is single-source (medium).
4. WiFiAnalyzer is a free, no-internet, F-Droid Wi-Fi tool (GPL-3.0). Its most-reacted issues are aliases and export (#116, #127, #152), but counts are tiny (max 5 reactions). It shows a niche exists, not strong demand. https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer. Medium-low.
5. Location-permission confusion: WiFiAnalyzer #220 (denial closed the app; an F-Droid user did not know why). https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/issues/220. High that the issue occurred. It is a single project, so generalisation is weak.
6. Network Analyzer lists text/CSV export on all tools in Pro. https://techet.net/netanalyzer/faq/various/10-whats-the-difference-between-the-free-and-pro-version.html. Medium (page may be outdated).
7. Android 17: local network protection is mandatory for apps targeting 37. ACCESS_LOCAL_NETWORK covers TCP and UDP incl. multicast and broadcast. Denial shows as timeouts or EPERM. The repo targets 36, so it is unaffected until the bump. https://developer.android.com/privacy-and-security/local-network-permission. High. ICMP gating is unverified.
8. WorkManager periodic work has a 15-minute floor and can be delayed or skipped. Standby buckets throttle. Foreground services cannot start from the background on Android 12+. https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work, https://developer.android.com/topic/performance/appstandby, https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start. High. UI must say "about every hour, last checked 14:05".
9. Permission guidance: ask in context, do not block the UI, respect denial. https://developer.android.com/training/permissions/requesting. High. Repo: LAN Scan launches two prompts on entry (LanScanScreen.kt:123-139). No settings deep link was found by grep (ACTION_APPLICATION_DETAILS_SETTINGS).
10. NN/g progressive disclosure and plain-language error guidance. https://www.nngroup.com/articles/progressive-disclosure/, https://www.nngroup.com/articles/error-message-guidelines/. High. Applying error guidance to results is an extrapolation.
11. Android tile and shortcut guidance: at most two tiles, tiles for frequent actions, about four shortcuts. https://developer.android.com/develop/ui/views/quicksettings-tiles, https://developer.android.com/develop/ui/compose/system/shortcuts/best-practices. High (tiles), medium (shortcuts). No shortcuts.xml or ACTION_SEND filter in the app manifest (grep).
12. 16 KB page size: updates that do not support it are blocked from Feb 1, 2027. NetLens ships native iperf. https://developer.android.com/guide/practices/page-sizes. High. Date-critical, about 6 weeks out.

Not evidenced: Reddit and Play review sentiment could not be read. The HN comment "Fing became a subscription" is one 2024 comment (https://hn.algolia.com/api/v1/items/41416406). It is not a user-preference claim. No ISP survey. No user research on the persona. Competitor details from search snippets (PingTools, Network Scanner, WiFiman current state) are excluded from decisions.

## Friction map (own-audit; tap counts from code reading, not device-observed)

| # | Friction today | Fix | Target |
|---|---|---|---|
| 1 | LAN Scan fires POST_NOTIFICATIONS and location prompts on entry, no rationale (LanScanScreen.kt:123-139); 4 interactions to first scan | Remove entry prompts after checking what depends on the notification permission; scan on the suggested-network chip; location only on explicit "Use my location" | 1 tap from tool, 0 prompts |
| 2 | Wi-Fi permanent denial is a dead end; no settings intent in repo (WifiScreen.kt:176-185) | Shared PermissionGate in core:ui with "Open settings" fallback | 1 tap to Settings when blocked |
| 3 | Diagnosis is a dead end (takes only onBack, NetLensNavHost.kt:111), no verdict, two preview buttons | Verdict, handoff chips, one "Report" button | Result to next tool: 1 tap; share: 2 taps for Pro, Copy for free |
| 4 | Watch setup: Pro-only, up to 4 controls, master switch alone watches nothing (WatchRunner.kt:38-50) | One toggle watches the current network, with confirmation | 1 toggle plus a one-time notification rationale and system prompt |
| 5 | Handoffs and History Rerun only prefill (PingViewModel.kt:100-104) | Autostart for user-initiated reruns and safe handoffs | Saves 1 tap |
| 6 | Saving a target needs a typed name, only after a run (SavedPingTargetDialogs.kt:36,57-62); rerun is 4 taps from launch | Default name = host; "Open and run" | Save 1 tap; rerun 2 taps |
| 7 | Empty host field; gateway field exists in NetworkInterfaceInfo.kt:9 but is unused in ping, traceroute and DNS (grep) | Prefill chips: gateway, last target, saved targets | 0-1 tap to start |
| 8 | Home: about 21 cards, no first-run guidance | "Start here" row (X6, cut candidate) | 1 tap to the likely tool |
| 9 | Share hidden for free users (ResultActions.kt:35-44) | Maintainer decision, open question 1 | n/a |

## Roadmap

Effort labels are the reviewer's estimates for one person, not evidence.

### Immediately

**N0. 16 KB page-size check** (S-M, release blocker). Verify ELF LOAD alignment of the native iperf libs, zipalign -P 16, and a device or emulator load test. Ship before Feb 1, 2027. Evidence 12. Also on the maintainer's open list.

### Now (v1.9, about 8-12 weeks)

**N1. Shared PermissionGate and prompt cleanup** (M)
- Problem: five inconsistent permission patterns, dead-end denial, two forced prompts on LAN Scan entry.
- Design: one sentence on why, then the system prompt only after a tap. Re-check on resume. "Open settings" appears only after permanent denial. Notifications are asked only when continuous ping or watch is turned on. Wi-Fi shows an inline "Location needed for nearby networks" card. First verify what Wi-Fi info works without location (the SSID likely does not).
- Before removing the LAN Scan entry notification prompt, check what LAN Scan notifications depend on it.
- Privacy: none. No new permission or destination.
- Dependencies: the component lives in core:ui. Features consume it.
- Verification: unit tests for the gate state machine (granted, denied, permanently denied). Device check on a fresh install for Wi-Fi, LAN Scan, ping and Devices.
- Kill: if the gate cannot cover Cell Tower in one pass, ship it for Wi-Fi and LAN Scan only.

**N2. Diagnosis verdict and next steps** (M, possibly M-L if a new core module is needed)
- Design: the passive snapshot auto-runs on open (no traffic, per diagnosis_intro). The verdict uses only what Android reports (for example "Android says this network has no validated internet", "VPN is on", "no DNS server configured"). Latency or DNS-speed verdicts appear only after the explicit endpoint check to www.google.com:443, which stays a separate button. Raw values in JetBrains Mono behind one "Details" expander. Each finding has one handoff chip (Ping, DNS, Traceroute) through the existing onNavigateToTool contract. Merge text and CSV preview into one "Report" dialog with a format toggle. Share stays Pro-gated unless open question 1 changes it.
- Privacy: unchanged. The report keeps omitting Wi-Fi names and IPs.
- Dependencies: verdict rules in core:network or a small new core module, no feature-to-feature imports.
- Verification: table-driven rule tests, including "not tested" and "blocked or filtered". Hostile-text tests for anything displayed. Device check of handoffs.
- Kill: if rules exceed about 8 or give wrong verdicts on 3 manual networks, show findings without a headline verdict.

**N3. Prefill, safe autostart and saved-target quick path** (M)
- Chips under the host field: gateway, last target, saved targets. A "Paste" chip reads the clipboard only when tapped, and the text is parsed and flattened. Autostart only for History rerun, saved-target "Open and run", and Fixed ping and Traceroute handoffs where the sanitized value is a valid host or IP. Hop-chip handoffs from traceroute stay prefill-only until bypass tests pass. Save defaults the name to the host and never overwrites user-edited names.
- Privacy: no new destination. Probes go only where the user asked.
- Dependencies: a suggestions provider and the saved-target dialog promoted to core:ui. Each feature keeps its own ViewModel and storage. A recents table needs a forward migration if saved-target storage cannot be reused.
- Verification: suggestion ordering and clipboard-parse tests. SSRF and bypass tests unchanged. Device check of autostart.
- Kill: drop autostart if it causes unintended traffic. Keep prefill.

### Next (v1.10-1.11)

**N4. One-toggle Network Watch with honest status** (M)
- Design: with the switch on while connected, the current network is watched after a confirmation that names the network. The first use asks for the notification permission (rationale, then system prompt). Cadence defaults to 1 hour under Advanced. A status line reads "about every hour, last checked 14:05, skipped: VPN". That needs a persisted last-run outcome, because DeviceWatchWorker returns success on all outcomes (DeviceWatchWorker.kt:28-41). Check first whether WatchRunner already batches alerts and baselines the first scan. NewDeviceNotifier posts one notification per device (NewDeviceNotifier.kt:30-75). Aim for one grouped notification per run. A quieter channel needs a new channel ID. Text goes through DisplayText.flatten.
- Pro-only today. Free users get one tappable Pro row (open question 2).
- Privacy: none. Local notifications only.
- Dependencies: notifier in core:scan, watch in feature:devices. Last-run record in preferences, or a Room table with a forward migration.
- Verification: batching, baseline and flattening unit tests. Device check of a router-swap rescan, and a Doze test (best-effort, documented).
- Kill: if WorkManager skips make "last checked" routinely stale, label it best-effort and stop promoting it.

**X1. Launcher shortcuts and a "Check connection" tile** (S-M)
- Four static shortcuts (Diagnosis, Ping, LAN scan, Speed test) on the existing netlens://feature deep links. The Ping shortcut relies on the N3 gateway chip. One tile that runs the passive Diagnosis and shows the verdict as subtitle, offered via requestAddTileService after the first Diagnosis run. Evaluate merging with the existing posture tile to stay at two.
- Verification: device check on two launchers. Unit test for tile state mapping.
- Kill: drop the tile if it duplicates the posture tile.

**X2. "Send to NetLens" share target** (S-M)
- ACTION_SEND text/plain opens a chooser (Ping, DNS, TLS, Traceroute, WHOIS) with the parsed host editable and a Run button. It never auto-runs. Reuse the existing sanitize and host predicates (ToolQuery.sanitize) in core. Flatten for display. New exported activity, so review the attack surface.
- Verification: parser tests with bypass cases (userinfo, ports, IPv6 literals, private ranges). Device check from a browser.
- Kill: if parsing needs per-tool special cases, support host or URL only.

**X3. "What changed" summary and Share diagnosis** (M)
- What changed: a read-only card (max 3 lines plus "see all") over snapshots and changes that already ship. Include gateway, DNS or channel diffs only if that data is already stored. Otherwise they need a migration, so treat them as a separate decision. It must not touch user-authored known_devices fields.
- Share diagnosis: plain-language summary with time, plus a technical block (ping, DNS, TLS stats; traceroute hop numbers without IPs by default; an explicit include-IPs toggle off by default). Read other tools' results through History or a core model, never from other features. Show a preview before sharing, as the report does today. Whether ISPs want IPs is unverified.
- Verification: diff logic and redaction default tests. TalkBack check.
- Kill: if diff noise (for example randomised MACs) makes the card wrong more than occasionally, limit it to gateway, DNS and band changes.

**X4. Wi-Fi export and device aliases** (S-M). AP list and survey comparison as text/CSV (names flattened). Aliases reuse known_devices user fields. First verify whether alias UX already exists in Devices detail. Coordinates only if opted in, with a privacy-text check. Evidence 4 is weak, so do this last. Kill: skip if aliases already exist.

**X5. Android 17 readiness spike** (L, not the bump)
- Deliverables: a local-network permission matrix on a target-37 build, large-screen behaviour, CT effects on the TLS inspector, widget bitmap limits, explicit FLAG_GRANT_READ_URI_PERMISSION on share intents, and a review of compileSdk 35 against targetSdk 36. Do not raise the target until the Play deadline requires it (the date for 37 is extrapolated, not published).
- The "Local network access" state card and the reachability classifier ("host down" versus "blocked by permission") ship with the bump, because they cannot be tested on target 36.
- Kill: if ICMP is gated and cannot be detected, show an explicit "may be blocked" state, never a false "down".

**X6. "Start here" row on Home** (S-M, cut candidate). A row driven by connection state (not connected: Diagnosis; connected with no scan: scan this network). No auto-pinning of favorites. Kill: if the posture hero already covers it, drop.

### Later (only if metrics or capacity allow)

- **L1. Honest-result vocabulary** (S): shared strings and components ("Not tested", "Blocked or filtered", "Based on N samples", "No permission") in core:ui. Needs a quick check with 3-5 real people. Kill: if testers misread two or more labels, revert to plain sentences.
- **L2. Port check from a device** (S-M): an entry point from device detail into the existing feature:portscan with a common-ports preset. First confirm that Port Scan restricts targets appropriately. No new destination. Kill: false "open" results on filtered hosts or support burden.
- **L3. Wake-on-LAN from a stored MAC** (S): feature/wol already exists (WolSenderImpl.kt). Confirm what exists and add only the inventory entry point. Depends on the permission matrix (UDP broadcast is gated under 37).
- **L4. Optional Wi-Fi RTT column** (M-L): only where FEATURE_WIFI_RTT is available. Adds NEARBY_WIFI_DEVICES, which must be disclosed in store text and Data safety. Only if survey users ask.
- **L5. Live Update ping notification** (S-M): eligibility unverified. Test on a device first. Cut candidate.

## Explicitly not doing

- Regional outage context: dropped by the maintainer. Fing's outage check is crowd-sourced and needs a cloud.
- Remote or 24/7 monitoring, shared workspaces, cloud API, cloud history sync: need a developer cloud or account.
- Device blocking and time limits: need a hardware agent or Desktop.
- Any new third-party endpoint, public IP or geo lookup, or router vulnerability database: each needs a new provider and disclosure in the privacy policy, store text and NonFreeNet text.
- Ads, analytics or crash SDKs to measure friction: violates the posture. Use manual device testing.
- Scheduled auto-start of the continuous ping foreground service: not allowed on Android 12+ without a user action. Scheduled checks use short WorkManager jobs.
- Automatic battery-optimisation exemption requests: Android says not to game buckets. Play policy was not checked.
- Raising targetSdk to 37 now.
- Switching ping to connectedDevice FGS type: specialUse is correct.
- Percentage or confidence bars on results: weak evidence. The L1 vocabulary is safer.
- A new home-screen widget: Glance constraints are costly and device-only.

## Open questions for the maintainer

1. Should free users get plain-text Share (Android share sheet), or a locked Share icon that explains Pro? This decides friction item 9 and X3.
2. Is the whole new-device watch Pro-only by design? If yes, the free row becomes one tappable Pro row. If not, free watch could have a cadence floor. Answer before store copy mentions alerts.
3. Does a free-user "Send diagnosis to my provider" (X3) belong in free or Pro?
4. Should the Diagnosis report offer an "include IPs" toggle (default off)? ISP expectations are unverified.
5. Appetite for a 3-5 person user test for N2 and L1 wording and for the persona hypothesis? No review or Reddit data was gathered.
6. Which release carries the 16 KB result (N0), given the Feb 1, 2027 block?

## Recommended answers (assistant recommendations, pending the maintainer)

The store text already says Pro unlocks "background watching of your home network and sharing results", and the FOSS build has every feature unlocked. These recommendations keep that promise.

1. **Free Share:** keep Share (the system share sheet and `.csv` file) in Pro, and keep Copy free. Show the Share icon locked, with one line saying what Pro adds, instead of hiding it. Copy covers pasting a report into an email or ticket. Changing the paid line is a monetization decision, not a friction fix.
2. **Watch is Pro:** yes, keep it. It is the one feature with ongoing background cost and the clearest upgrade reason. Free users keep manual scans and the saved-scan comparison. Show one tappable Pro row and do not mention alerts in free-tier copy.
3. **Free "send diagnosis to my provider":** do not build a separate feature. The free path is Copy of the plain-text report (already free), and the share sheet stays Pro. This is the same answer as question 1.
4. **Include-IPs toggle:** yes, off by default, per report and not remembered, with the preview showing exactly what is included. It may add only the public target and public hop addresses. Private addresses and Wi-Fi names stay excluded, with no toggle. ISP expectations are unverified, so ship it with the Diagnosis work and keep it easy to remove.
5. **User test:** yes, but small: 3 to 5 people, about 20 minutes each, on the Diagnosis verdict wording and one task ("send this to your provider"). Run it on screenshots or the phone-check build before building the verdict. It also tests the household-helper persona.
6. **Which release carries the 16 KB check:** v1.8.0, before tagging. Static alignment checks passed and the x86_64 library loads under 16 KB page-size emulation in CI (#292), but the arm64 library has not been loaded on a real 16 KB-page device (see the LAN throughput feasibility spec). Find a way to run LAN Throughput once on a 16 KB arm64 device or emulator image before tagging. Whether a phone you own can boot in 16 KB mode is unverified here. **Done December 23:** the published 1.8.0 libraries load on a 16 KB arm64 kernel in QEMU ([record](../superpowers/specs/2026-12-07-lan-throughput-feasibility.md#16-kb-arm64-load-december-23)).
