---
title: "Read ping's hop address from both iputils formats, and treat only an echo reply as arrival"
author: Bearyjd
date: 2026-12-14
branch: fix/traceroute-hop-parsing
id: l-5e088562
scope: repo
status: active
src: agent
touches:
  - "feature/traceroute/src/main/kotlin/com/ventouxlabs/netlens/feature/traceroute/engine/TracerImpl.kt#sourceAddress"
---

Decided: TracerImpl stops on the first echo reply, not by comparing the hop with InetAddress.getByName(host), because ping resolves the name itself and may pick another record or address family. AOSP's external/iputils prints 'From X: icmp_seq=' and 'bytes from X:', while a desktop iputils (20250605) omits the colon after From, so a local ping run does not show Android's format; read the AOSP source instead. X is 'name (ip)' without -n. Watch out: InetAddress.getByName does a DNS lookup for anything that is not a literal, so check text with parseIpLiteral before it can reach ipwho.is. Not tried on a phone. Code review found that a character-class pre-check was not enough: 'address:' passed it and reached getByName, so parseIpLiteral now checks the whole syntax.
