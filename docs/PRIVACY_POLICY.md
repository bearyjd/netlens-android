# NetLens Privacy Policy

_Last updated: 2026-12-25_

NetLens ("the app") is a network diagnostics toolkit for Android. This policy
explains what data the app accesses, what it does with it, and what it never
does.

## Summary

- NetLens does not collect, transmit, or sell any personal data to its
  developer.
- NetLens has no user accounts, no analytics SDK, no crash reporting SDK, and
  no advertising SDK.
- Scan results, history, and settings are stored on your device, not synced to
  a NetLens server. Information can leave the device through a diagnostic
  request or when you choose to export or share it.
- Some tools, and a scheduled background refresh, make direct network requests
  to third-party services (see below) — these go straight from your device to
  that service, never through NetLens's developer.

## Data stored on your device

NetLens stores the following locally, using Android's app storage:

- Scan history and results (ping, traceroute, DNS, LAN scan, port scan, and
  other tool history)
- LAN Throughput history (from version 1.8.0): for each completed test, the time,
  the local IPv4 address and port of the iPerf3 server you entered, the
  direction, the requested and measured duration, the bytes transferred, and the
  speed. Cancelled, failed and refused tests are not saved.
- A network change log (connectivity events such as Wi-Fi or cellular going up
  or down)
- Discovered LAN device inventory (IP/MAC address, hostname, vendor — from
  your own local network)
- Saved LAN snapshots, including optional scan coordinates, and saved Wi-Fi
  surveys with named spots and serving access points
- Named diagnostic targets and queries, stored separately from History
- Endpoint Monitor targets and their uptime/latency history
- Wake-on-LAN target list
- App settings (theme, widget configuration)
- From version 1.8.0, up to 200 device alerts, including the device name,
  address and vendor at the time of the alert. Deleting the corresponding device
  removes its alerts.

History entries (including LAN scan history and LAN Throughput results) and
network change log events older than 90 days are deleted when the app's process
starts. You can also clear all history from the History screen. Neither removes
saved LAN snapshots (under **LAN Scan > Saved**) or their coordinates; they are
kept until you delete them there or uninstall the app.

Exports may include details from the selected result. The Connection Diagnosis
report (from version 1.8.0) includes only the previewed check results and omits
Wi-Fi names and IP addresses. Its CSV option carries the
same results; sharing it first writes the previewed text to a file in the app's
private cache so the app you choose can read it. Closing the preview writes no
file. Shared files stay in the cache until you clear it, Android reclaims the
space, or you uninstall the app. From version 1.8.0, the Wi-Fi network list and
Wi-Fi survey comparison can be exported too. The network list includes
Wi-Fi network names. The comparison includes survey and spot names; a survey is
named after the connected Wi-Fi network unless you change it. Neither includes
hardware addresses or coordinates. Shared CSV files are kept in the cache in the
same way.

From version 1.8.0, two features take text from outside the app. **Paste** reads
the clipboard only when you tap it, and fills in the host. **Send to NetLens**
receives text you share from another app and keeps only the host and port. Neither
starts a request until you do, and the original text is not saved.

Uninstalling the app deletes this data. NetLens has no server component and
no account system, so there is nothing for the developer to retain after
uninstall.

## Permissions and why NetLens requests them

| Permission | Why |
|---|---|
| Internet / network state | Every network diagnostic tool needs to make network requests and read connectivity state to function. |
| Access Wi-Fi state / change Wi-Fi state / change Wi-Fi multicast state | Wi-Fi Analyzer, mDNS Browser, and LAN Scan need to read Wi-Fi state and enable multicast to discover devices and services on your local network. |
| Access fine location | Android gates Wi-Fi and cellular details behind this permission. LAN Scan also lets you explicitly attach a location to a scan. NetLens does not track your location in the background. Android asks only when you use a feature that needs it, and the app offers a shortcut to its settings page if you have blocked it. |
| Post notifications | Used for the status of a running continuous ping, and for alerts when a new device appears on your network — only if you allow notifications. |
| Foreground service | Keeps a continuous ping running reliably while you have the app open. |

## Third-party network requests

A few tools connect to third-party services to do their job. Most run only when
you open the relevant screen. The exception is the widget refresh: once you have
opened the app, it is scheduled about every 30 minutes while a network is
connected, whether or not you have added a home-screen widget. It measures
latency to Google Public DNS (8.8.8.8) with a ping and a TCP connection to port
53. If you have allowed the IPinfo lookup (on the IP Info screen or in widget
settings), it also fetches your public IP from ipinfo.io. DNS Lookup uses
8.8.8.8 as its default resolver, and the latency monitor pings 1.1.1.1
(Cloudflare) by default; both can be changed. If you enter a DNS over HTTPS
DNS over TLS or DNS over QUIC address as the resolver, DNS Lookup sends its queries to that server, and your
phone's own DNS is used to find the server itself.

- **ipinfo.io** — IP Info screen, and (once you have allowed it) the widget
  refresh that supplies the home-screen widget's public-IP display. From
  version 1.10.0, the app also contacts **v6.ipinfo.io**, run by the same company, from the
  IP Info screen. If your network has IPv6, this shows it your public IPv6
  address. The widget refresh does not contact it.
- **ipwho.is** — Traceroute hop geolocation
- **api.abuseipdb.com** — IP reputation lookup (only if you supply your own
  API key)
- **speed.cloudflare.com** — Speed Test tool
- **whois.iana.org**, then the registry WHOIS server it refers to — WHOIS tool
- **www.google.com:443** — the Connection Diagnosis tool's optional endpoint
  check (from version 1.8.0). Only **Run endpoint check** sends a hostname
  lookup via the app's default network and attempts a TLS handshake with Google.
  It does not request a web page or upload the report. The separate **Check
  connection** step reads Android's network state without sending a probe, and newer versions run it
  by themselves when the tool opens.

Some tools check for a VPN that answers probes itself by connecting over TCP to
addresses reserved for documentation, which no device holds. From version 1.8.0,
when your target's traffic goes into a VPN, Ping may also ping `198.51.100.254`
and `203.0.113.254` for the same reason, when a run starts, again before it is
saved, and periodically during a continuous run. Traceroute does the same,
before a trace starts and again when it has finished.

Watching a network in Devices (from version 1.8.0) may open one secure
connection to your own router, on your local network, when Android hides the
router's hardware address. NetLens reads only the router's certificate, to
recognise the network, and sends no other data. This happens when you turn on
Watch for a network or watch it again, and at most once in each background check.

LAN Throughput (from version 1.8.0) contacts no third party. A test sends
generated data between your phone and the iPerf3 server you enter, which must be
a private address on the Wi-Fi network you are connected to.

Requests go directly from your device to the destination. A service may see the
source IP address and data required for the diagnostic you chose. NetLens's
developer does not receive or store this traffic.
Refer to each service's own privacy policy for how they handle requests they
receive.

## Pro purchase (Google Play version only)

The Google Play version of NetLens offers an optional one-time "Pro" purchase
via Google Play Billing to unlock share/export features. Purchase processing,
payment details, and receipt validation are handled entirely by Google Play —
NetLens never sees your payment information. The app only stores whether you
have an active purchase, encrypted, on your device, so it can unlock Pro
features locally. (The open-source FOSS build has Pro features on by default and
has no Play Billing.)

## What NetLens does not do

- No ads
- No analytics or telemetry SDKs
- No crash reporting SDKs
- No user accounts or sign-in
- No selling or sharing of data with third parties for advertising purposes
- No knowing collection of information from children under 13

## Open source

NetLens is licensed under AGPL-3.0. The full source code is available at
<https://github.com/bearyjd/netlens-android> — you can verify everything in
this policy directly against the code.

## Contact

Questions about this policy or the app: privacy@ventouxadvisoryco.com

Bug reports and feature requests: <https://github.com/bearyjd/netlens-android/issues>
