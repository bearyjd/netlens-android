# NetLens Privacy Policy

_Last updated: 2026-12-07_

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
- Some tools make direct network requests to third-party services at your
  request (see below) — these go straight from your device to that service,
  never through NetLens's developer.

## Data stored on your device

NetLens stores the following locally, using Android's app storage:

- Scan history and results (ping, traceroute, DNS, LAN scan, port scan, and
  other tool history)
- Discovered LAN device inventory (IP/MAC address, hostname, vendor — from
  your own local network)
- Saved LAN snapshots, including optional scan coordinates, and saved Wi-Fi
  surveys with named spots and serving access points
- Named diagnostic targets and queries, stored separately from History
- Endpoint Monitor targets and their uptime/latency history
- Wake-on-LAN target list
- App settings (theme, widget configuration)
- In the unreleased build, up to 200 device alerts, including the device name,
  address and vendor at the time of the alert. Deleting the corresponding device
  removes its alerts.

Exports may include details from the selected result. The unreleased Connection
Diagnosis report includes only the previewed check results and omits Wi-Fi names
and IP addresses.

Uninstalling the app deletes this data. NetLens has no server component and
no account system, so there is nothing for the developer to retain after
uninstall.

## Permissions and why NetLens requests them

| Permission | Why |
|---|---|
| Internet / network state | Every network diagnostic tool needs to make network requests and read connectivity state to function. |
| Access Wi-Fi state / change Wi-Fi state / change Wi-Fi multicast state | Wi-Fi Analyzer, mDNS Browser, and LAN Scan need to read Wi-Fi state and enable multicast to discover devices and services on your local network. |
| Access fine location | Android gates Wi-Fi and cellular details behind this permission. LAN Scan also lets you explicitly attach a location to a scan. NetLens does not track your location in the background. |
| Post notifications | Used for optional alerts — e.g. a continuous ping finishing, or a new device appearing during LAN Scan — only if you enable them. |
| Foreground service | Keeps a continuous ping running reliably while you have the app open. |

## Third-party network requests

A few tools connect to third-party services to do their job. Most run only when
you open the relevant screen. The home-screen widget refreshes on a schedule once
you add it: it opens a TCP connection to Google Public DNS (8.8.8.8, port 53) to
measure latency, and fetches your public IP from ipinfo.io only after you grant
its consent. DNS Lookup uses 8.8.8.8 as its default resolver, and the latency
monitor pings 1.1.1.1 (Cloudflare) by default; both can be changed.

- **ipinfo.io** — IP Info screen, and (if you enable it) the home-screen
  widget's public-IP display
- **ipwho.is** — Traceroute hop geolocation
- **api.abuseipdb.com** — IP reputation lookup (only if you supply your own
  API key)
- **speed.cloudflare.com** — Speed Test tool
- **whois.iana.org**, then the registry WHOIS server it refers to — WHOIS tool
- **www.google.com:443** — the unreleased Connection Diagnosis tool's optional
  endpoint check. Only **Run endpoint check** sends a hostname lookup via the
  app's default network and attempts a TLS handshake with Google. It does not
  request a web page or upload the report. The separate **Check connection**
  action reads Android's network state without sending a probe.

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
features locally. (The open-source FOSS build, which you build from source, has Pro features on by
default and has no Play Billing.)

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
