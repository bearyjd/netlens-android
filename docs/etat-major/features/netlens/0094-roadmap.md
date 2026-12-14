---
id: 0094
project: netlens
title: Private Wi-Fi survey comparison export prototype
status: proposed
problem: WiFiman reports signal during a walk and its floor-plan workflow has hardware
  prerequisites. Whether NetLens users need to share a named-spot comparison outside
  the app remains unverified.
outcome: After verifying the existing on-device comparison and reviewing user evidence,
  test a local export prototype with spot labels, paired readings, and signal deltas.
milestones:
- milestone:netlens/m6
acceptance:
- id: a1
  text: For two completed surveys, exported readings and deltas match the on-screen
    comparison, and unmatched spots are identified without a fabricated delta.
- id: a2
  text: The preview omits SSIDs, BSSIDs, and coordinates and shows spot labels before
    sharing.
- id: a3
  text: The prototype uses saved measurements without triggering a new scan or requiring
    a gateway integration.
research:
- research:0092#f5
- research:0092#f6
---
