---
id: 0093
project: netlens
title: Structured private Connection Diagnosis reports
status: proposed
problem: People asking for help may need to compare individual diagnostic checks after
  sharing a report. Network Analyzer Pro documents text and CSV export, while demand
  for structured NetLens reports remains a hypothesis.
outcome: After the existing plain-text report flow is verified, evaluate a user-initiated
  CSV option with a preview and the same privacy defaults.
milestones:
- milestone:netlens/m5
acceptance:
- id: a1
  text: Preview and sharing produce the same CSV payload, with one row per reported
    check and an explicit outcome for inconclusive checks.
- id: a2
  text: The payload omits SSIDs, BSSIDs, and IP addresses. Cancelling the preview
    creates no shared file.
- id: a3
  text: Opening or exporting the preview starts no network check.
research:
- research:0092#f4
---
