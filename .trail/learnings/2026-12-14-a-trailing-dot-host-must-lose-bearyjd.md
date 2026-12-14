---
title: A trailing-dot host must lose the dot before the TLS socket sees it
author: Bearyjd
date: 2026-12-14
branch: fix/small-input-findings
id: l-311c243a
scope: repo
status: active
src: agent
touches:
  - "feature/tls/src/main/kotlin/com/ventouxlabs/netlens/feature/tls/engine/TlsInspectorImpl.kt#socketAddress"
---

TlsInspectorImpl resolves a dotted name as typed and connects to an InetAddress whose host name has no dot, because the socket takes the SNI server name from that string. Conscrypt (2.5.2 openjdk build, run on the desktop JVM) sends no server name at all for 'nas.example.test.'; JDK 17 trims the dot itself, so a ClientHello test on the JVM passes with or without the strip. Test socketAddress().hostString instead. TlsInspectorImpl sets no endpoint identification algorithm and no HostnameVerifier, so the inspector checks the certificate chain but not that the certificate names the host. InetAddress.getByAddress(name, bytes) drops an IPv6 zone, so a link-local result is rebuilt with Inet6Address.getByAddress(name, bytes, scopeId). WHOIS refuses a trailing dot, so the TLS screen's WHOIS chip strips it.
