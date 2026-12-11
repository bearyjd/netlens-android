---
id: 0091
title: ChatGPT research
status: unreviewed
provenance: ai-generated
sources:
- url: https://help.fing.com/hc/en-us/articles/18357551035804-Timeline-of-Events
  date: '2026-07-08'
  kind: docs
  evidence: author
- url: https://www.pingplotter.com/download/release-notes/
  date: '2026-05-12'
  kind: docs
  evidence: author
- url: https://apps.apple.com/sa/app/ubiquiti-wifiman/id1385561119
  date: '2025-03-17'
  kind: docs
  evidence: author
- url: https://www.reddit.com/r/Ubiquiti/comments/1crah9a/wifiman_wizard_export/
  date: '2024-05-13'
  kind: reddit
  evidence: author
- url: https://github.com/EnthusiastDeveloper/NetInspector/releases/tag/v0.4.0
  date: '2026-08-24'
  kind: docs
  evidence: author
- url: https://github.com/EnthusiastDeveloper/NetInspector/issues/26
  date: '2026-08-25'
  kind: github-issue
  evidence: author
- url: https://github.com/EnthusiastDeveloper/NetInspector/issues/25
  date: '2026-08-25'
  kind: github-issue
  evidence: author
- url: https://github.com/EnthusiastDeveloper/NetInspector/issues/26
  date: '2026-08-25'
  kind: github-issue
  evidence: opinion
- url: https://www.reddit.com/r/androidapps/comments/1xpxxxf/is_there_an_app_to_monitor_internet_connectivity/
  date: '2026-11-07'
  kind: reddit
  evidence: firsthand
findings:
- id: f1
  text: Shipped. Fing documents a network timeline with online and offline events
    and the elapsed time in the previous state.
  source: https://help.fing.com/hc/en-us/articles/18357551035804-Timeline-of-Events
  evidence: author
  conflicts_with: []
- id: f2
  text: Shipped. PingPlotter 5.27.5 added finer timeline scrubbing and revised live
    scrolling so users can inspect a moment and follow recent samples.
  source: https://www.pingplotter.com/download/release-notes/
  evidence: author
  conflicts_with: []
- id: f3
  text: Shipped. WiFiman for iOS 1.34.0 added floor plan export and sharing and added
    jitter measurement to its speed test.
  source: https://apps.apple.com/sa/app/ubiquiti-wifiman/id1385561119
  evidence: author
  conflicts_with: []
- id: f4
  text: User requested. A WiFiman user asked how to share evidence of expected signal
    coverage after an installation.
  source: https://www.reddit.com/r/Ubiquiti/comments/1crah9a/wifiman_wizard_export/
  evidence: author
  conflicts_with: []
- id: f5
  text: Shipped. The Android NetInspector v0.4.0 release lists comparison of two saved
    WiFi scans, plus background scanning and alerts for new or vanished devices.
  source: https://github.com/EnthusiastDeveloper/NetInspector/releases/tag/v0.4.0
  evidence: author
  conflicts_with: []
- id: f6
  text: Publicly announced as a maintainer proposal. NetInspector issue 26 describes
    a connection timeline for access point handoffs with signal strength at each transition.
  source: https://github.com/EnthusiastDeveloper/NetInspector/issues/26
  evidence: author
  conflicts_with: []
- id: f7
  text: Publicly announced as a maintainer proposal. NetInspector issue 25 describes
    a background monitor that records packet loss and round-trip times over longer
    intervals than its interactive live chart.
  source: https://github.com/EnthusiastDeveloper/NetInspector/issues/25
  evidence: author
  conflicts_with: []
- id: f8
  text: Inferred. NetInspector may eventually align roaming events with ping losses
    in a shared view, given the separate maintainer proposals for both signals.
  source: https://github.com/EnthusiastDeveloper/NetInspector/issues/26
  evidence: opinion
  conflicts_with: []
- id: f9
  text: User requested. A first-hand poster says mobile internet dies for several
    minutes many times a day and asks for an app that shows when the dead periods
    occur, to send as a report to their provider. Replies point to existing tools
    such as KeepItUp, which logs timestamped ping checks.
  source: https://www.reddit.com/r/androidapps/comments/1xpxxxf/is_there_an_app_to_monitor_internet_connectivity/
  evidence: firsthand
  conflicts_with: []
collected_by: chatgpt
unresolved:
- 'f1: Timing accuracy and availability for all subscription levels or monitoring
  setups. A later read of the page (2026-12-11, by Codex, not a person) confirms device
  online and offline events with time in the previous state, and network outages with a
  duration. It describes no recovery event for network outages and no label for gaps
  where nothing was measured.'
- 'f2: Desktop release behavior was documented rather than reproduced; it does not
  establish demand in a mobile scanner.'
- 'f3: Android parity, document formats, and whether a signal or latency time series
  can be exported.'
- 'f4 conflicts: A reply in the same thread points to sharing a completed map. F3
  records a later iOS release.'
- 'f4 evidence: Retagged from firsthand to author; the poster does not report using
  WiFiman themselves. The thread is about a coverage map, not latency.'
- 'f4: One anecdote about WiFi coverage; it does not establish demand for host latency
  reports or a current missing WiFiman feature.'
- 'f5: Whether change comparison works across network transitions or compares host
  latency samples.'
- 'f6: Issue is open with no milestone at review; it is not a release commitment.'
- 'f7: Issue is open with no milestone at review; release, device coverage and battery
  cost are unknown.'
- 'f9: Read from a page the maintainer pasted. One poster on one phone, 5 up and 11
  down votes. The exact date came from Codex; the page shows only 1mo ago. The need
  is an exportable outage log, not labelling gaps in the live Ping chart.'
- 'f8 conflicts: F6 and F7 describe separate features and neither promises a combined
  view.'
- 'f8: Treat this as a hypothesis. A maintainer rejection or documented designs that
  keep the two records separate would weaken it.'
---
