---
id: 0092
title: ChatGPT research
status: unreviewed
provenance: ai-generated
sources:
- url: https://help.fing.com/hc/en-us/articles/26812095708828-Recent-Network-Events
  date: '2026-05-14'
  kind: ux
  evidence: author
- url: https://www.reddit.com/r/Ubiquiti/comments/1n97z5v/wifiman_signal_mapping/
  date: '2025-09-05'
  kind: ux
  evidence: firsthand
- url: https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/issues/302
  date: '2020-07-16'
  kind: ux
  evidence: firsthand
findings:
- id: f1
  text: Shipped — Fing Mobile’s Timeline of Events lets a home-network administrator
    open a chronological list from the dashboard and tap an event for details. Fing’s
    documentation confirms the path from overview to detail.
  source: https://help.fing.com/hc/en-us/articles/26812095708828-Recent-Network-Events
  evidence: author
  conflicts_with: []
- id: f2
  text: Shipped — Fing Desktop monitors the network while it runs. Fing also offers
    an Agent for uninterrupted monitoring on a supported host, making it a comparison
    for device history and alerts collected outside the phone.
  source: https://help.fing.com/hc/en-us/articles/25623428953116-Understanding-Monitored-Networks-in-Fing
  source_date_missing: true
  evidence: unverified
  conflicts_with: []
- id: f3
  text: Shipped — In Network Analyzer Pro’s Android Tools History, users can star
    a query and tap a saved entry to restore its previous parameters. The documented
    flow lets users reuse a query without re-entering its details.
  source: https://techet.net/netanalyzer/help-android
  source_date_missing: true
  evidence: unverified
  conflicts_with: []
- id: f4
  text: Shipped — Network Analyzer Pro for Android documents plain-text and CSV export
    across its tools, giving users a way to share results or analyze them outside
    the app.
  source: https://techet.net/netanalyzer/faq-an/purchases/10-whats-the-difference-between-the-free-and-pro-version
  source_date_missing: true
  evidence: unverified
  conflicts_with: []
- id: f5
  text: Shipped — WiFiman Mobile’s Signal tab shows signal strength, throughput, latency,
    and roaming while a user walks a network served by a UniFi gateway. Ubiquiti documents
    Floorplan Mapper for LiDAR-equipped mobile devices.
  source: https://help.ui.com/hc/en-us/articles/205204150-Using-WiFiman
  source_date_missing: true
  evidence: unverified
  conflicts_with: []
- id: f6
  text: User requested — In WiFiman’s floor-plan capture flow, a Pixel 8 Pro owner
    asked how to make wall detection work after the app logged signal strength during
    a walk but drew no walls.
  source: https://www.reddit.com/r/Ubiquiti/comments/1n97z5v/wifiman_signal_mapping/
  evidence: firsthand
  conflicts_with: []
- id: f7
  text: Shipped — VREM WiFiAnalyzer’s Channel Graph plots access-point signal by channel,
    and Channel Rating summarizes channel choices with stars. The manual documents
    pinch and swipe for navigating the graph on 5 and 6 GHz.
  source: https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/blob/main/USER_MANUAL.md
  source_date_missing: true
  evidence: unverified
  conflicts_with: []
- id: f8
  text: User requested — A WiFiAnalyzer user asked for more accurate access-point
    widths in the Channel Graph after two networks they expected to overlap appeared
    separate.
  source: https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer/issues/302
  evidence: firsthand
  conflicts_with: []
- id: f9
  text: Inferred — In a Wi-Fi analyzer’s refresh flow, a populated chart can show
    an earlier scan even after a new refresh was requested. Android documents that
    its scan API can return previous results while the current scan is unfinished
    or after it fails.
  source: https://developer.android.com/develop/connectivity/wifi/wifi-scan
  source_date_missing: true
  evidence: unverified
  conflicts_with: []
collected_by: chatgpt
unresolved:
- 'f1: On-device discoverability, event freshness indicators, empty and error states,
  touch target size, or TalkBack.'
- 'f2: Alert latency, how gaps are represented when the host goes offline, or entitlements
  for each plan.'
- 'f3: Whether selecting a query starts network traffic, whether deletion can be undone,
  or whether the star control is discoverable and labelled in TalkBack.'
- 'f4: Which fields are included, whether users can preview or redact the output,
  or whether metadata is consistent across tools.'
- 'f5: Supported Android models, how the screen explains unmet prerequisites, capture
  progress and recovery, or accessibility.'
- 'f6 conflicts: Another Pixel 8 Pro owner in the thread reported successful signal
  mapping and did not confirm wall detection.'
- 'f6: App and Android versions, whether the two users had comparable conditions,
  or whether wall detection works on that model today.'
- 'f7: Tap or accessibility-action alternatives to the gestures, TalkBack descriptions
  of chart values, contrast, large-text and rotation behavior, or stale-data feedback.'
- 'f8: The reporter’s interpretation of the RF overlap, whether the closed issue led
  to a shipped change, or whether the current graph reproduces the example.'
- 'f9: Whether any compared app presents cached results as fresh, or how each app
  reports a throttled or failed refresh on a real device.'
---
