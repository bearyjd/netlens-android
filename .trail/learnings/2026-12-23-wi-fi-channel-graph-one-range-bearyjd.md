---
title: "Wi-Fi channel graph: one range calculation and two axis scales"
author: Bearyjd
date: 2026-12-23
branch: fix/wifi-channel-range
id: l-f6cec93a
scope: repo
status: active
src: agent
touches:
  - feature/wifi/src/main/kotlin/com/ventouxlabs/netlens/feature/wifi/engine/ChannelRater.kt
  - feature/wifi/src/main/kotlin/com/ventouxlabs/netlens/feature/wifi/engine/ChannelCalculator.kt
---

## Decided
channelGraphLayout draws each network over ChannelRater.occupiedRange, so the graph and the crowding card cannot disagree. This settles the "ChannelGraph still draws each curve centred on the primary channel" warning in the 2026-12-22 channel rating learning.

When all networks are on one band the axis is true to frequency: channel 14 lands at 15.4 and 6 GHz channel 2 at -3, and their labels move with them. Plotting them at their own numbers would show channel 2 overlapping channel 1, which it does not. With several bands the numbers mean different frequencies, so each network is placed from its primary channel number instead, as before.

## Watch out
ChannelCalculator is the only frequency-to-channel mapping; ChannelRater's list of rarely allowed channels relies on it for the numbers. Survey points saved earlier on channels 169, 173 or 177 keep the stored channel 0. The graph was not checked on a phone.
