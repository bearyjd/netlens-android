---
id: 0091
project: netlens
title: Explain gaps and recovery in live ping
status: proposed
problem: The existing Ping chart shows timeout bars, but a missing reply alone cannot
  confirm a send or distinguish a timeout estimate from a pause in sampling.
outcome: Show observed replies, inferred timeouts, and known unsampled intervals in
  the existing Ping view, with an explicit recovery marker when a reply follows a
  gap.
research:
- research:0091#f1
- research:0091#f2
milestones:
- milestone:netlens/m3
acceptance:
- id: a1
  text: A replay labels an inferred timeout, an intentionally unsampled interval and
    the first subsequent reply distinctly in text.
- id: a2
  text: A late reply replaces its inferred timeout without adding a duplicate record.
- id: a3
  text: When run timing cannot establish a pause or an attempted send, the view describes
    the available evidence without claiming the host went offline.
---
