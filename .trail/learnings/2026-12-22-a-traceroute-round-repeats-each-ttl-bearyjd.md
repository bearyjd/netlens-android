---
title: "A traceroute round repeats each TTL towards the traced address, not the host name"
author: Bearyjd
date: 2026-12-22
branch: feat/trace-hop-addresses
id: l-29bd3382
scope: repo
status: active
src: agent
---

## Decided
A measuring round sends its repeated TTL probes to the address the trace itself probed at that TTL (TracerouteHop.probedIp, read from ping's PING header), because a name with several addresses can resolve to another server later, and that server's path would read as a route change. The VPN checks of a round therefore ask about those addresses as well as the name, with test connections for one VPN-carried address per family, since rotating DNS can give one address per TTL.

## Tried and ruled out
Keeping a "destination unreachable" sender as an address at the TTL: it can be a nearer router or the phone itself. Listing the destination at every TTL that it answers when the route gets shorter: it answers all probes sent past it, so only the lowest TTL counts.

## Watch out
A different address at a TTL does not prove a route change. Each ping process has its own ICMP id, which load-balancing routers may hash on, and a hop that was silent in the trace may just answer this time, so the screen text names all three causes. The PING header formats come from iputils' source, not from a phone; if the address cannot be read for any hop, a round silently repeats no TTL and only pings the known addresses.
