# NetLens competitive feature roadmap

Draft based on NetLens 1.6.0 and public Android product documentation reviewed November 28, 2026. Start with saved targets and inventory changes, then build a connection diagnosis that can use the results from tools NetLens already ships. The phases are proposed priorities without release dates.

## Android benchmarks

| Product | Comparable capability | NetLens 1.6.0 baseline and opportunity |
| --- | --- | --- |
| Fing Mobile | Device recognition, status alerts, and crowdsourced outage information. Fing documents deeper continuous monitoring with Desktop or Agent. [Fing Mobile](https://www.fing.com/app/) | Persistent inventory, device evidence and overrides, saved scan snapshots, and new-device watch already ship. Add a useful record of what changed and when. |
| Network Analyzer Pro | Starred queries and scans, tool-to-tool navigation, and text or CSV export. [Android Pro features](https://techet.net/netanalyzer/faq-an/purchases/10-whats-the-difference-between-the-free-and-pro-version) | NetLens has tool favorites, history, and context handoffs. Make a specific host or query easy to save, rerun, and share. |
| WiFiman | Live signal, latency, throughput, and roaming metrics with a UniFi Gateway. Floorplan mapping requires a LiDAR-equipped device. [Ubiquiti documentation](https://help.ui.com/hc/en-us/articles/205204150-Using-WiFiman) | NetLens already saves named survey spots and records their serving AP. Add roaming events and a direct comparison between two walks. |
| VREM WiFiAnalyzer | AP signal over time and channel ratings. [Official repository](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer) | NetLens has a channel graph and live survey signal. A band-specific channel rating is a smaller follow-up to survey comparison. |
| Hurricane Electric Network Tools | iPerf 2 and 3 and progressive traceroute. [Official tool list](https://networktools.he.net/) | NetLens has internet speed testing and visual traceroute. A LAN throughput test provides a separate measurement against a user-controlled endpoint. |

NetLens baseline references: [changelog](../../CHANGELOG.md), [feature map](../CODEMAPS/features.md), [device inventory handoff](../handoffs/release-v1.4.0-2026-10-21.md).

## First phase

1. **Saved diagnostic targets.** Save a named target from a Ping, DNS, Traceroute, or TLS result. Reopen it with the original options filled in and run it explicitly. A saved target should survive History's 90-day cleanup. Ping shipped in PR #238. DNS Lookup adds named domains and record-type selections next. Traceroute and TLS Inspector remain open.
2. **Inventory changes and alert history.** Compare two saved snapshots from the same network and show new devices, devices absent from the later scan, and changed addresses where identity is supported. Let users review new-device notifications from Devices and mute repeat alerts for a known device. Keep comparisons read-only. Verify that an incomplete scan and a device changing IP do not create false claims of departure or arrival.

## Next phase

3. **Guided connection diagnosis.** Make one user-started check show current network and captive-portal state, DNS resolution, and reachability of a known endpoint. Report evidence and inconclusive checks individually, and let the user preview a shareable report with SSIDs and local addresses omitted by default. Test captive portals, DNS failures, endpoint-specific failures, and VPN routing on real devices. Android exposes validation and captive-portal state through network capabilities. [Android network state documentation](https://developer.android.com/develop/connectivity/network-ops/reading-network-state)
4. **Wi-Fi survey comparison.** Show signal change at matching named spots across two saved surveys and mark serving AP changes during a walk. Include scan age if channel ratings are added. Android throttles active Wi-Fi scans, and the existing survey can continue using connected-link samples for live signal. [Android Wi-Fi scanning documentation](https://developer.android.com/develop/connectivity/wifi/wifi-scan)

## Later candidates

5. **LAN throughput.** Evaluate a foreground iPerf3 client against a user-supplied server. Start with TCP, download and upload directions, cancellation, and History integration. Check FOSS packaging and license compatibility before choosing an implementation.
6. **Outage context and advanced diagnostics.** Consider a regional outage lookup after guided diagnosis ships and only if a suitable provider supports a private, opt-in lookup. Progressive traceroute and richer DNS response details are separate candidates for users who need deeper path or resolver analysis.

## Platform checks

Test local-network permission denial and recovery for inventory and LAN throughput. Use the evidence Android exposes for device matching and retain manual corrections. Android restricts access to `/proc/net`, and local-network access rules apply to both direct connections and discovery. [Android 10 privacy changes](https://developer.android.com/about/versions/10/privacy/changes), [Android local-network permissions](https://developer.android.com/privacy-and-security/local-network-permission)
