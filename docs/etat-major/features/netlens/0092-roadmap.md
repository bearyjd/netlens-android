---
id: 0092
project: netlens
title: Wi-Fi Analyzer scan freshness
status: proposed
problem: Android can return previous scan results after a failed or unfinished refresh,
  so a populated channel graph can be mistaken for a new measurement.
outcome: Label cached results with their age when known and show whether a refresh
  is running, succeeded, or failed.
milestones:
- milestone:netlens/m4
acceptance:
- id: a1
  text: On a successful refresh, show the new results and their capture time.
- id: a2
  text: If a refresh fails and cached results remain, keep their original capture
    time and identify them as earlier results in text.
- id: a3
  text: With no cached data, show an empty state with the available recovery action.
    Announce refresh outcomes through TalkBack.
research:
- research:0092#f9
- research:0092#f7
---
