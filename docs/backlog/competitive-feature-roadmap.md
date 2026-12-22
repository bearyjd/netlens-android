# NetLens competitive feature roadmap

Status reviewed December 22, 2026 against the v1.7.0 release tag and master at `b4406682`.
**v1.8.0 is a release candidate: not tagged, not published.** See the [changelog](../../CHANGELOG.md) for tagged releases. The phases are priorities,
not release commitments. The competitive baseline below was recorded in November 2026.

Next-phase proposal (not adopted): [next-phase roadmap proposal](next-phase-roadmap-proposal-2026-12-17.md).

## Android benchmarks

| Product | Comparable capability | NetLens 1.6.0 baseline and opportunity |
| --- | --- | --- |
| Fing Mobile | Device recognition, status alerts, and crowdsourced outage information. Fing documents deeper continuous monitoring with Desktop or Agent. [Fing Mobile](https://www.fing.com/app/) | Persistent inventory, device evidence and overrides, saved scan snapshots, and new-device watch already ship. Add a useful record of what changed and when. |
| Network Analyzer Pro | Starred queries and scans, tool-to-tool navigation, and text or CSV export. [Android Pro features](https://techet.net/netanalyzer/faq-an/purchases/10-whats-the-difference-between-the-free-and-pro-version) | NetLens has tool favorites, history, and context handoffs. Make a specific host or query easy to save, rerun, and share. |
| WiFiman | Live signal, latency, throughput, and roaming metrics with a UniFi Gateway. Floorplan mapping requires a LiDAR-equipped device. [Ubiquiti documentation](https://help.ui.com/hc/en-us/articles/205204150-Using-WiFiman) | NetLens already saves named survey spots and records their serving AP. Add roaming events and a direct comparison between two walks. |
| VREM WiFiAnalyzer | AP signal over time and channel ratings. [Official repository](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer) | NetLens has a channel graph and live survey signal. A band-specific channel rating merged in #365 (unreleased, not tried on a phone); signal over time for each AP does not ship. |
| Hurricane Electric Network Tools | iPerf 2 and 3 and progressive traceroute. [Official tool list](https://networktools.he.net/) | NetLens has internet speed testing and visual traceroute. A LAN throughput test provides a separate measurement against a user-controlled endpoint. |

NetLens baseline references: [changelog](../../CHANGELOG.md), [feature map](../CODEMAPS/features.md), [device inventory handoff](../handoffs/release-v1.4.0-2026-10-21.md).

## Release readiness

v1.8.0 (28) still needs a signed build, the maintainer's confirmation of the signing certificate
SHA-256, the tag, the [F-Droid merge request](../fdroid-mr-1.8.0.md) (not submitted) and F-Droid
verification. Before tagging, the maintainer also has to choose the commit: Connection Diagnosis CSV
(#281), Wi-Fi scan freshness (#282), the Ping crash fix (#283) and the VPN ping check (#285) merged
after 1.8.0 was prepared and are still under Unreleased in the changelog. See the
[review handoff](../handoffs/unreleased-review-2026-12-07.md#before-tagging-choose-the-commit) for
that choice, the release steps, local verification and open phone checks. That list predates the
later merges, up to #368, which are also under Unreleased; the choice of commit has to cover them.

| Area | Current status | Remaining |
| --- | --- | --- |
| Saved targets | Ping and DNS shipped in v1.7.0. Traceroute and TLS merged after the tag and are listed in the 1.8.0 changelog | Phone checks passed on December 11 (fill, explicit run, survive Clear History; see the [handoff](../handoffs/unreleased-review-2026-12-07.md#saved-traceroute-and-tls-targets)); both entries are in the 1.8.0 notes. Open and run and the host as default name merged later (#353, #354; unreleased) |
| LAN inventory | Snapshot evidence merged in #248; comparison, alert history and swipe-to-scan merged in #251 | v21→v22 verified on a copy of the debug database. UI checks ran on a Pixel on December 11 (see the [design spec](../superpowers/specs/2026-12-06-inventory-changes-design.md#combined-phone-check-debug-app-only)); folding with a picker open also held on December 13; an “Address changed” device cannot occur on a real phone scan (Android hides MACs) and is covered by seeded-scan UI tests. A summary of the latest two comparable saved scans merged in #360 (no phone check). Port Scan and Wake-on-LAN entry points on a saved device merged in #368 (no phone check) |
| Connection Diagnosis | Passive check, opt-in DNS/TLS, and private report preview merged in #251 | Phone checks done: normal Wi-Fi, VPN on, no default network and a sign-in network before and after authenticating (December 13). The privacy policy covers its Google check (#278); the store description (`full_description.txt`), the F-Droid `NonFreeNet` text and its merge request description now name the tool and `www.google.com:443` (merged in #312; the F-Droid text is drafted, not submitted). Re-read the channel text against the privacy policy before tagging. The CSV option (#281) merged later and has no phone check. A summary with saved tool history merged in #361 (no phone check) |
| Wi-Fi survey comparison | Saved-survey comparison and adjacent-capture AP markers merged in #251 | Stationary pass and a walk between mesh nodes done (repeated-name skip, same-AP result, rotation, AP-change marker, +37 dB delta); not tested: whether a band change on the same node reads as an AP change. Network and comparison export (#362) and a per-band channel rating (#365) merged later, with no phone check |
| LAN throughput | Routing and cancel proven on phones (#267); `core:iperf` engine merged (#269); first screen added; completed runs saved to History (schema v23) | Iperf notices ship in the app (#275). F-Droid NDK and srclib metadata is prepared (#280) but not submitted. The x86_64 library loads under 16 KB page-size emulation (4 KB kernel) on an API 35 emulator (#292, December 14). Still open: a 16 KB load check of the arm64-v8a library on a device (static alignment passed December 14), Wi-Fi loss through the app (not run December 14; no phone accepted ADB), and the Android local-network permission matrix (not run; paths listed in the [readiness notes](android17-readiness-2026-12-22.md)). The file-by-file license audit is done (#294, [record](../iperf-license-audit.md)); it leaves the `timer.{c,h}` credit and the NDK startup object for the maintainer to judge |

## First phase

1. **Saved diagnostic targets.** Ping (#238), DNS Lookup (#239), Traceroute (#246), and TLS Inspector (#247). Targets preserve their original options, run only on request, and are separate from History's 90-day cleanup.
2. **Inventory changes and alert history.** Snapshot evidence merged in #248. Comparison reports devices not seen, not departures. Repeat-alert muting remains deferred until alerts from an existing row are demonstrated.

## Next phase

3. **Guided connection diagnosis.** Make one user-started check show current network and captive-portal state, DNS resolution, and reachability of a known endpoint. Report evidence and inconclusive checks individually, and let the user preview a shareable report with Wi-Fi names and IP addresses omitted. Test captive portals, DNS failures, endpoint-specific failures, and VPN routing on real devices. Android exposes validation and captive-portal state through network capabilities. [Android network state documentation](https://developer.android.com/develop/connectivity/network-ops/reading-network-state)
4. **Wi-Fi survey comparison.** Show signal change at matching named spots across two saved surveys and mark serving AP changes during a walk. Include scan age if channel ratings are added (the #365 card shows when the scan was taken). Android throttles active Wi-Fi scans, and the existing survey can continue using connected-link samples for live signal. [Android Wi-Fi scanning documentation](https://developer.android.com/develop/connectivity/wifi/wifi-scan)
   - Merged in #251: compare completed surveys by unique spot name, showing earlier/later signal and the dB change. A change marker refers to the APs saved at adjacent captures, not a record of every roam. No new scans or schema changes are needed. A stationary phone verified the skipped name and same-AP result, and a walk between two mesh nodes verified the change marker and a non-zero delta (December 13).

### Guided diagnosis verification

- Merged in #251: **Connection Diagnosis** in Connectivity takes a manual snapshot of the app's default network: transport, VPN context, and Android's validation and captive-portal signals. It sends no outbound probes. The existing `NetworkMonitor.isOnline` is not a substitute for validation.
- Show missing capabilities and network changes as inconclusive evidence. Do not infer “DNS is broken” or “internet is down” from validation alone, and do not bypass a VPN to make a result look successful.
- The optional endpoint check discloses `www.google.com:443` before sending any traffic. It resolves the hostname on the app's default network and attempts a direct, verified TLS handshake, without sending an HTTP request. It reports DNS and TLS separately, skips direct TLS on a proxy-configured network or an unsuitable answer, and discards results if the default network changes.
- The report preview uses the same text that Copy and Share export. It includes only completed checks, warns that they may have run on different networks, and excludes SSIDs and IP addresses entirely.
- Phone check: run on normal Wi-Fi, with the device's VPN active, with no default network, and on a sign-in network before and after authenticating. Verify separate DNS/TLS outcomes and that copied/shared text matches the preview.
- The privacy policy discloses the optional Google destination for 1.8.0 (#278). Do not add it to notes for v1.7.0 or earlier.

## Later candidates

5. **LAN throughput.** Evaluate a foreground iPerf3 client against a user-supplied server. Start with TCP, download and upload directions, cancellation, and History integration. Check FOSS packaging and license compatibility before choosing an implementation.
   - [Feasibility spike](../superpowers/specs/2026-12-07-lan-throughput-feasibility.md): source-built `libiperf` crossed the Android compiler and ELF alignment checks. The runtime harness then proved per-socket Wi-Fi routing, refusal under a VPN, and cancel (including a stalled server and Wi-Fi loss). The `LAN Throughput` screen runs one foreground TCP test against a user-supplied private IPv4 server and saves completed runs to History through schema v23; cancelled, failed and refused runs are never stored.
6. **Outage context and advanced diagnostics.** Consider a regional outage lookup after guided diagnosis ships and only if a suitable provider supports a private, opt-in lookup. Progressive traceroute and richer DNS response details are separate candidates for users who need deeper path or resolver analysis.
   - [Feasibility spec](../superpowers/specs/2026-12-14-later-candidates-feasibility.md): Richer DNS response details is implemented (unreleased, not yet tried on a phone). Progressive traceroute is implemented as the spec's recommended option, **Measure hops** (#313, unreleased, not yet tried on a phone): user-started rounds that ping each discovered hop address, up to 10, with sent, received, loss and min/average/max. #366 (unreleased, not tried on a phone) adds several addresses per TTL across measuring rounds. Not done from the spec: forcing IPv4 for the trace. Outage context was dropped by the maintainer on December 16, 2026 (no provider fits: Cloudflare Radar needs a token and is non-commercial licensed, IODA has no published terms); do not reopen it without a provider that allows an open-source app, free and paid, to query it. The traceroute parsing problem the spec records was fixed in #289, also not tried on a phone.

## Platform checks

Test local-network permission denial and recovery for inventory and LAN throughput. Use the evidence Android exposes for device matching and retain manual corrections. Android restricts access to `/proc/net`, and local-network access rules apply to both direct connections and discovery. [Android 10 privacy changes](https://developer.android.com/about/versions/10/privacy/changes), [Android local-network permissions](https://developer.android.com/privacy-and-security/local-network-permission)
