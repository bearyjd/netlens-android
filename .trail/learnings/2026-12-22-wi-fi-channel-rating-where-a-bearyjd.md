---
title: "Wi-Fi channel rating: where a wide channel really sits"
author: Bearyjd
date: 2026-12-22
branch: feat/channel-rating
id: l-7d23ee53
scope: repo
status: active
src: agent
---

## Decided
ChannelRater derives the 5/6 GHz range of 40/80/160 MHz networks from the primary channel and the fixed block layout, and uses ScanResult centre frequencies only for 2.4 GHz 40 MHz, 320 MHz and 80+80. Reason: ScanResult.frequency is the primary 20 MHz channel, not the middle, and centerFreq0/1 for 160 MHz may be the 80 MHz half or the whole channel. For 320 MHz the ScanResult docs say centerFreq0 is the centre, but AOSP (15 and main, EhtOperation.getCenterFreq0/1) puts the primary 160 MHz centre there and the 320 MHz centre in centerFreq1, so the rater takes whichever value is a real 320 MHz centre (6105 + n*160). If a range cannot be known, count the primary only and disclose it; WifiScannerImpl reports an unknown width as 0, not 20.

## Tried and ruled out
Putting the rating card above the network list: WifiContent is a fixed Column, so with the 200 dp graph it squeezes the list out on a phone. It is a list item instead. Recommending a best channel: Android does not expose which channels the router or country permits.

## Watch out
ChannelGraph still draws each curve centred on the primary channel, so the graph and the rating can disagree about which channels a wide network covers. Not checked on a phone.
