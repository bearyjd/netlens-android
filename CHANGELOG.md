# Changelog

All notable changes to NetLens will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/),
and this project adheres to [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [1.10.0] - 2026-12-25

### Added
- **DNS Lookup over HTTPS.** Settings → DNS resolver now also takes the `https://` address of a DNS over
  HTTPS server. Lookups then go to that server only, and a failed one is not repeated over plain DNS.
  Results show the server's name but not the rest of its address, which can hold a personal ID.
- **DNS Lookup over TLS.** The same setting takes a DNS over TLS server, such as `tls://dns.example`, with
  port 853 unless you add another. The server's certificate must be valid for the name or address you
  entered, and a failed lookup is not repeated over plain DNS.
- **DNS Lookup over QUIC.** The same setting takes a DNS over QUIC server by name, such as
  `quic://dns.example`, with the same port, certificate check and no fallback. An IP address does not
  work here. It uses the open-source Kwik library, listed under Settings → Open-source notices.
- **IPv6 addresses in Ping, the latency monitor, Traceroute, Port Scanner and TLS Inspector.** Before,
  they were refused, even when tapped from a DNS Lookup result. Addresses that start with `fe80` are
  not supported, because they only work together with a network interface.
- **Ping and Traceroute can use a name's IPv4 or IPv6 address.** Automatic uses IPv4 when the name has
  an IPv4 address, as before, and now reaches names that only have IPv6.
- **IP Info shows your public IPv6 address** next to the IPv4 one, when your network has both. It asks
  IPinfo's IPv6 server, `v6.ipinfo.io`, for it. On a network where only IPv6 works, IP Info now shows
  that address instead of an error.
- **Copy and share in Security Posture, Wi-Fi Audit and Endpoint Monitor.** Sharing is part of Pro, as in
  the other tools. Endpoint Monitor leaves out user names, passwords and everything after `?` in an
  address, because those can hold a secret. Wi-Fi Audit says how many findings you dismissed.

### Fixed
- **IP Info** no longer shows the address of the network you were on before, for up to an hour after
  switching. When IPinfo refuses a lookup, for example after too many, it says so instead of showing
  an empty result.

## [1.9.0] - 2026-12-24

### Added
- **Wake-on-LAN targets show their broadcast address and port.** Both can be checked and changed when
  you add or edit a saved target. Before, a new target silently took the values in the Quick Send form
  and they could not be changed later. On Android 12 and later the window shrinks when
  the keyboard opens, so its buttons stay in view on small screens and with large text.

### Fixed
- **NetLens says when Android 17 blocks it from your local network.** With Nearby devices turned off
  for NetLens in Android settings, LAN Scan found only the phone and Port Scanner called open ports
  closed, with no reason given. LAN Scan, Port Scanner, Ping, Traceroute, TLS Inspector, the mDNS
  browser, Wake-on-LAN, LAN Throughput and the latency monitor now say so and show how to allow it.
  Blocked runs are not saved. Ping, Port Scanner, Traceroute and TLS Inspector still work for public
  hosts.
- **Network Watch** records a check that Android blocked as not done and leaves your devices and alerts
  as they were.
- **Wi-Fi Analyzer** includes networks on 5 GHz channels 169, 173 and 177 in the 5 GHz list and crowding
  card. The channel graph now draws wide networks over the channels they really use, so it agrees with
  the card.
- **Traceroute → Measure hops** no longer lists the destination under more than one hop when the route
  gets shorter while it is measuring.

### Changed
- Refreshed the startup profile for the current screens.

## [1.8.0] - 2026-12-23

### Added
- **LAN Throughput.** Measure TCP throughput to an iperf3 server on your own Wi-Fi network, upload or
  download, for 5 to 30 seconds. Targets must be private (RFC 1918) addresses on the connected Wi-Fi
  subnet; the test is refused while a VPN is the default network and cannot be started from a link.
  Finished runs are saved to History. Not available on 32-bit devices. Uses iperf 3.22.1; its license
  notices are under **Settings → About → Open-source notices**.
- **Saved LAN scan comparison.** Saved scans record the network and whether the scan reported a
  problem. In **LAN Scan → Saved**, compare two matching snapshots; weak network matches require
  confirmation and snapshots without a usable network record cannot be compared. Results distinguish
  address changes from tentative address matches and never treat “not seen” as a departure.
- **Device alert history.** Review up to 200 new-device and identity-conflict alerts under
  **Devices → Alert history**, even when Android notifications are off. Tap an alert to open its
  device. Alerts follow merged devices and are removed when the corresponding device is deleted.
- **Smart LAN subnet suggestion.** Swipe or tap the suggested Wi-Fi or Ethernet subnet to fill the
  range and scan. NetLens does not overwrite a manual range or start from a stale suggestion.
- **Connection Diagnosis.** Check the app's default network, VPN context, Android validation, and
  sign-in portal state without sending probes. An optional check discloses `www.google.com:443` and
  reports DNS and TLS separately. Preview the exact text before copying or sharing a report;
  reports exclude Wi-Fi names and IP addresses.
- **Wi-Fi survey comparison.** In **WiFi Analyzer → Coverage**, compare signal readings at
  uniquely named spots across two saved surveys. Survey rows mark different access points between
  adjacent captures; they do not claim to track every roam.
- **Saved TLS targets.** Save the host and port of a successful inspection under a name, then open it
  from the TLS Inspector toolbar to fill in both fields. Nothing runs until you tap Inspect. Saved
  targets are kept when History is cleared or old entries are removed.
- **Saved Traceroute targets.** Save the host of a finished trace under a name, then open it from the
  Traceroute toolbar to fill in the field. Nothing runs until you tap Trace. Saved targets are kept
  when History is cleared or old entries are removed.
- Open Port Scan or Wake-on-LAN from a saved device. "Check ports" fills in the
  device's IP address and "Wake" fills in its MAC address; nothing is scanned or
  sent until you tap the button on that screen. "Wake" appears only when the
  device has a MAC address that can be woken. Save or undo unsaved changes to
  the device first. Tried on a Pixel 8 Pro: "Check ports" only filled in the address. "Wake" has not been
  tried on a phone.
- Wake-on-LAN links (`netlens://feature/wol?query=<MAC>`) can fill in a MAC
  address, and running a Wake-on-LAN entry again from History now fills in its
  MAC address and the broadcast address it was sent to. Neither sends anything until you tap Send. When a MAC address is
  filled in this way, the Quick Send form is shown above your saved targets.
  Tried on a Pixel 8 Pro with a made-up MAC address; no computer was woken.
- Home can now suggest a first step. With no network connection it offers Connection Diagnosis; on
  Wi-Fi or Ethernet with no LAN scan in History it offers LAN Scan. Tapping the row only opens the
  tool and never starts a scan. Tried on a Pixel 8 Pro: the LAN Scan row appeared
  on Wi-Fi. Tapping it, and the offline row, were not tried.
- Wi-Fi Analyzer has a channel crowding card for the selected band (Pro). It rates each 20 MHz
  channel Light, Moderate or Heavy from the networks in the last scan, counting their signal and
  channel width, and lists the channels where no networks were seen. It shows when the scan was
  taken and says when it is based on earlier results. The card counts only networks the phone could
  hear: it does not measure traffic or other interference or predict speed, and your router or
  country may not allow every channel shown. Tried on a Pixel 8 Pro in the
  5 GHz band.
- Preview and copy Wi-Fi networks as CSV or compare two saved surveys and
  export the comparison as text or CSV. Pro users can share from the preview.
  These exports omit hardware addresses and coordinates.
  Tried on a Pixel 8 Pro: the network list preview. Not tried: sharing it, or exporting a comparison.
- Preview a connection diagnosis alongside the latest saved Ping, DNS, TLS
  and Traceroute statistics. The summary omits hosts and IP addresses.
  Tried on a Pixel 8 Pro with a saved trace.
- See what changed between the latest two saved LAN scans of the same
  verified network. Uncertain observations are counted separately.
  Not yet tried on a phone.
- Share a host or web URL to NetLens, edit the destination and choose a
  diagnostic. Nothing starts until you tap Run.
- Added host and web URL parsing for incoming text shares. Only the destination
  host and explicit port are retained.
- Turn on Network Watch to confirm your first network and choose whether to
  receive notifications. Change the hourly schedule under Advanced.
- If Android stops exposing a watched router’s hardware address, you can now
  re-watch the network with its certificate and keep the watch’s settings and history.
- Watch now says “Couldn’t verify this network” when the address range matches a
  certificate-based watch but NetLens cannot confirm the network’s identity.
- Paste a host into Ping, DNS Lookup, Traceroute or TLS Inspector. The app reads
  the clipboard only on tap and waits for you to start the check.
- **One notification per scan, and a quiet first sweep of a watched network.** Several new devices
  found in one scan are now one notification that gives the count and lists a few names, instead of
  one per device; a later scan replaces it rather than stacking. The first background sweep of a
  newly watched network records its devices without alerting on any of them, so turning on Watch no
  longer raises an alert for every device on the network. Each new device still gets its own row in
  the alert history, and the notification channel is unchanged. Tried on a Pixel 8 Pro on a fresh
  install: watching the network recorded 40 devices with no notification and no alert rows, and the
  next background run found two new devices and posted one "2 new devices detected" notification
  with two alert rows. Not tried: how the notification looks in the shade, a run that replaces an
  unread notification, or a failed first sweep.
- Choose Open and run for a saved target, or rerun a supported History entry.
  Ping and Traceroute handoffs can start directly. Hop chips still only fill the field.
- **Watch this network now works on phones that cannot read the router's hardware address.** When
  Android hides the ARP table (as on a Pixel 8 Pro), NetLens makes one secure handshake with the
  router and recognises the network by the router's certificate key. Before watching, a dialog names
  the network and, for a certificate match, says it is slightly less certain than a hardware address.
  If the router cannot be verified, nothing is watched and the screen says so; the network name and
  address range are never used to recognise a network. The background check makes at most one
  handshake per run, only when a watched network is recognised this way and you are on its address
  range, and not while a VPN carries that range. Phones that can read the hardware address behave as
  before and never make the handshake. Tried on a Pixel 8 Pro (Android hides the ARP table) with the
  home router: the dialog appeared with the certificate wording, Cancel wrote nothing, confirming
  watched the network, and a background run recognised it and recorded its devices. A changed
  certificate key, or the right key on another address range, was not swept. Not tried: a router
  without a self-signed certificate (the refusal), a VPN, or a different router.
- **Network Watch says when it last checked.** With the switch on and a network watched, a line under
  it reads, for example, "About every hour, last checked 14:05. Android may run checks late." If the
  latest background run did not check, it says why and when: skipped because of a VPN, not on a
  watched network, or failed after its retries. A skipped run never makes the network look freshly
  checked. Tried on a Pixel 8 Pro: the line is hidden with the switch off or no network watched, reads
  "About every 15 minutes / hour / 6 hours" as the cadence changes, and showed "not checked yet. Not
  on a watched network at 04:50" after the first background run. A run that checked, a VPN skip and a
  failed run were not tried on a device.
- Saving a Ping, DNS, Traceroute or TLS target starts with the checked host as
  its name. You can still edit it before saving.
- **Host suggestions in Ping.** Under the host field, chips offer, in this order, your router (the
  gateway of the Wi-Fi or Ethernet network you are on; not offered on mobile data or a VPN), the last
  host you pinged and your saved targets, up to five in all. Tapping one only fills the field; nothing runs until you press Start. The
  chips grey out while a run is going, and a host that Ping would refuse is never offered. They use
  only what is already on the device. Tried on a Pixel 8 Pro on Wi-Fi: the chips, their order, a tap
  filling the field without starting a run, and the router chip leaving when the network went away
  and coming back when the screen resumed.
- Launch Diagnosis, Ping, LAN scan or Speed test from the app icon. The new
  Check connection tile shows Android’s network status without sending traffic.
- **Host suggestions in DNS Lookup, Traceroute and TLS Inspector.** The same chips as in Ping appear
  under the host or domain field. DNS Lookup and TLS Inspector offer the last host and your saved
  targets; Traceroute also offers your router (Wi-Fi or Ethernet only, and not an IPv6 router address,
  which Traceroute refuses). A saved TLS target fills the port too, and its chip shows host:port. A tap
  only fills the field; nothing runs until you start the tool. The chips grey out while a lookup,
  trace or inspection runs, and while Traceroute measures hops. Tried on a Pixel 8 Pro on Wi-Fi: the
  router chip in Traceroute, the last-domain chip in DNS Lookup, and a saved TLS chip restoring its
  port; each tap only filled the fields. Not tried with a saved port other than 443.
- **A way out of a denied location permission in Wi-Fi Analyzer and Cell Tower.** When Android has
  stopped showing the location prompt, the screen now says so and offers **Open settings**, which opens
  this app's page in Android settings. Back returns to the screen, and the grant is picked up on
  return. After the app restarts, one tap on Grant is still spent before **Open settings** appears.
  Tried on a Pixel 8 Pro.
- **A plain-language answer in Connection Diagnosis.** The screen now runs Android's own network
  check when it opens (it sends no traffic) and leads with one headline, such as "Android has not
  confirmed internet access" or "Name lookup (DNS) failed", with the rest noted below it. A finding
  can offer next-step buttons that open Ping, DNS Lookup, Traceroute, TLS Inspector or VPN status with the
  test host filled in. The raw evidence rows are behind **Show details**. Headlines say only what
  their source can show: Android's signal does not test DNS, and the endpoint check, which still runs
  only from its own button, tests one host. No new service is used. Tried on one phone with a working
  network, no network, a broken Private DNS and a proxy; the VPN note, the private-address finding and
  screen-reader output are covered by tests only.
- **Hop statistics in Traceroute.** After a trace finishes, **Measure hops** runs one measuring
  round per tap, up to 10 rounds. Each round repeats the trace's own probe once per hop, towards the
  address that was traced, then pings each address found so far once. It shows sent, received, loss
  and the fastest, average and slowest time per address; Copy and Share include them. Another
  address that answers at a hop is listed there with its own numbers instead of being merged, up to
  3 per hop and 10 per trace. The route may have changed, several routers may share the traffic, or
  a hop that was silent in the trace may simply have answered this time. The numbers time an echo to
  the router itself, not the trace's own probe, and routers often ignore or rate-limit pings, so
  loss at one hop with none further on is not loss on the path. A VPN found answering probes itself
  before or after a round discards the trace, including any new addresses. No new service is used:
  hop locations still come from ipwho.is, and a new public address is looked up there once per
  trace. History keeps the trace as it was first saved. Tried on a Pixel 8 Pro: one round
  on a one-hop trace to the router.
- **More detail in DNS Lookup.** Each record type now says what the server replied: records, no
  record of that type, a name or alias target that does not exist (NXDOMAIN), an error code such as
  SERVFAIL, no response in time, or a failed query. Other records in the answer, such as the CNAME chain behind an address, are listed.
  **Show details** gives the server, the header flags and the authority section, and Copy and Share
  include them. A record type that times out no longer discards the others. History still saves only
  records of the types you asked for, and lists only the types that were answered. NetLens does not validate DNSSEC.
- **CSV option for Connection Diagnosis reports.** **Preview CSV** shows one row per reported check,
  with an explicit outcome when a check was inconclusive or not attempted. Copy or share exactly the
  previewed text; sharing sends it as a `.csv` file. Like the text report, it excludes Wi-Fi names and
  IP addresses, and it runs no network check.
- Ping tells apart the ways a reply can be missing: a timeout ping reported, a timeout inferred
  because a later packet was answered, and silence where not even the send is confirmed. The first
  reply after a gap is marked. None of these says the host was offline.
- Continuous Ping can be paused and resumed. The pause is shown in the results, the chart and the
  exported text as a time when nothing was sent.

### Changed
- The Wi-Fi Analyzer channel graph draws 320 MHz networks at their reported width instead of as
  20 MHz. Not yet tried on a phone.
- DNS Leak Test: the status shown before you run a check now reads "Not tested", using wording that
  other tools can share. Not yet tried on a phone.
- **LAN Scan and Devices ask for permissions when you use them.** Opening LAN Scan no longer shows the
  notification and location prompts. Location is asked for when you tap **Use my location**.
  Notifications are asked for when you turn on Watch in Devices, with the existing settings chip as the
  fallback. Someone who never turns on Watch no longer gets new-device notifications from scans they
  run. Tried on a Pixel 8 Pro, including the case where Android has stopped showing the notification
  dialog: the chip then opens this app's notification settings and Back returns to the app.
- **Wi-Fi Analyzer scan freshness.** The network list shows when Android captured the results (or
  that the time is unknown) and says in text whether a refresh is running, succeeded or failed.
  After a failed or unanswered refresh, results are labelled as earlier results and keep their
  original capture time. With nothing to show, a **Try again** button is offered. Refresh start and
  outcome are announced to TalkBack, and copied or shared text includes the capture time.
  Network names in that text are kept to one line, so a crafted name cannot add rows.
- **SSDP discovery in the LAN scan is stricter.** It lists only devices that answer from inside the
  IPv4 range being scanned; IPv6 and off-range responders no longer appear. A scan pass accepts at
  most 128 distinct responders, so a flood of forged replies cannot grow the list. Replies from
  outside the range do not count toward that limit.

### Fixed
- A LAN scan opened in History lists device addresses instead of fragments of the stored data.
- LAN scan and Wi-Fi survey comparisons keep their selections when the screen is recreated.
- Editing a saved Wake-on-LAN target no longer replaces its broadcast address and port with the ones
  in the Quick Send form.
- Typing a MAC address in Wake-on-LAN no longer scrambles the order of the characters
  ([#348](https://github.com/bearyjd/netlens-android/pull/348), thanks to @nova2moon).
- Fixed Send to NetLens opening with an empty host when a browser included a
  link preview alongside the shared URL.
- Fixed launcher shortcuts that appeared in the menu but targeted an invalid
  package on Android API 37.
- Ping's pause handling is tighter. Pause lengths and the one-hour limit on a continuous run no
  longer follow the wall clock, and time spent paused no longer counts toward that limit. A pause
  under a second reads "under a second" instead of "0s". TalkBack announces a pause and describes
  the latency chart, and all three timeout labels ("timeout", "inferred timeout" and "no reply seen,
  send not confirmed") use the text font instead of the monospace one. A continuous run left paused
  for an hour now ends, is saved to History, and says it stayed paused.
- Traceroute's measuring rounds no longer count a reply faster than one millisecond (`time<1 ms`)
  or one with a decimal comma as lost, which had overstated loss. A hop with a link-local IPv6
  address (`fe80::`) is no longer pinged, since it showed 100% loss, and says it was not measured.
- Endpoint Monitor's detail screen no longer draws its back and check buttons under the status bar,
  and system Back returns to the list from it.
- The private-address check now refuses `0.0.0.0` and `::`, which reach the phone itself.
- HTTP Tester and Endpoint Monitor's "check now" no longer refuse a public address as private. The
  name lookup ran on the main thread, where Android does not allow it.
- A `netlens://` link from another app can no longer fill a host or URL field with a misleading
  address, such as `http://192.168.1.1@evil.example`, and a malformed link no longer crashes the app.
- Another app can no longer open a NetLens screen with input that skips the checks made on links.
- A `netlens://` link now fills in TLS Inspector and HTTP Tester when that screen is already open.
- The home-screen widget cleans the provider, network number and country text from the public IP
  lookup before showing it.
- History shows a saved mDNS scan as a list of services with their type and address, instead of
  fragments of the stored data.
- TLS Inspector checks that the certificate is for the name you entered. If it is not, the chain
  is still shown with a warning, which Copy and Share include, and History does not record it as
  valid. Before, only the chain was checked. Not yet tried on a phone.
- The home-screen widget cleans the Wi-Fi network name before showing it, so a crafted name cannot
  break a line or reorder text.
- History shows a saved traceroute's hops as numbered lines with the address, and the time
  where one was measured, instead of fragments of the stored data.
- Wi-Fi Analyzer cleans network names on screen, in the network list, connected network, channel
  graph and coverage survey, so a crafted name cannot break a line or reorder text. Spot names in a
  shared or copied survey are kept to one line. A long name cut short on the channel graph no
  longer splits a character in two, and neither does a long survey or spot name cut short when it is
  saved; an emoji built from several characters can still be shortened.
- **Open-source notices** now include the NetBSD Foundation notice from the iperf source, which
  iperf's own license file does not carry.
- Text from servers and devices has control, bidirectional-override and invisible characters
  removed before it is shown, copied or shared in more places: TLS certificate names, WHOIS records
  and reverse DNS names, HTTP headers and bodies, mDNS names and TXT records, IP and hop location
  details, DNS leak resolver names, the mobile operator name, the Wi-Fi Audit network name, error
  messages in several tools, saved device names, and saved History, Network Log and Monitor entries.
  WHOIS records and HTTP bodies keep their line breaks, so copied or shared HTTP bodies can differ
  from the bytes received. The home screen widget's provider and country names are not covered.
  Not yet tried on a phone.
- Ping no longer crashes when the address contains a space, for example one a keyboard inserts after
  a dot ([#250](https://github.com/bearyjd/netlens-android/issues/250)). The same crash in the home
  screen's Latency Monitor is fixed too. Ping, Traceroute, Port Scanner, TLS Inspector and Latency
  Monitor now remove spaces typed next to dots and colons.
- The address fields of Ping, Traceroute, Port Scanner and TLS Inspector ask for the URL keyboard.
- Ping has a second check for a VPN that makes up replies (#236). When the target goes through a VPN,
  it also pings two reserved addresses that no device can hold. If both reply, Ping warns that replies
  may be fake and does not save the run. Not yet tried against RethinkDNS on a device.
- Ping, Traceroute, Port Scanner and TLS Inspector accept a fully qualified name that ends in a dot,
  such as `nas.local.`. Latency Monitor accepts it too. TLS Inspector looks the name up as typed and
  asks the server for it without the dot. Its WHOIS button passes the name without the dot.
- The home screen's Latency Monitor now shows an error when it refuses the host or cannot start the
  ping, and when the ping stops without a reply, as it does for a name that does not resolve. These
  errors no longer include the system's own message.
- The Latency Monitor's settings keep the typed host and alert threshold when the screen is rotated.
- A continuous ping started from the notification permission prompt keeps its host if the screen is
  rotated while the prompt is open.
- Traceroute reads each hop's address from the output of Android's `ping` correctly. It now stops at
  the destination instead of probing on to hop 30, and shows numeric addresses, so hop locations can
  be found. A finished trace is now kept in History even if you leave or start another while
  locations are still loading. `ping` no longer looks up router names, and only a public IP address is ever sent to the
  location lookup. Tried on a Pixel 8 Pro with a one-hop trace to the router; longer routes were not tried.
- Traceroute shows an error for a name that cannot be looked up, or when `ping` cannot send the first probe,
  instead of 30 rows of timeouts.
- Traceroute stops at a reply saying the destination network, host, port or protocol is
  unreachable, or that the packet was filtered, and shows which address sent it. It used to ignore the reply and probe on to
  hop 30.
- Traceroute has Ping's second check for a VPN that makes up replies (#236): when the target goes
  through a VPN, it also pings two reserved addresses that no device can hold. If both reply, no
  trace is shown or saved. Under a VPN that does not answer them, the trace starts a few seconds
  later than before. The VPN check, the
  lookup and send errors, and the unreachable replies have not been tried on a phone.

## [1.7.0] - 2026-12-05

### Added
- **Saved Ping targets.** Save a completed Ping run under a name, then open it later to fill in the
  host and the packet count or continuous mode. Nothing runs until you tap Ping.
- **Saved DNS queries.** Save the domain and record types from a completed lookup under a name, then
  open it from the DNS toolbar to fill in the form. The lookup uses your current resolver setting.
- Saved targets and queries are kept when History is cleared or old entries are removed.

### Fixed
- **False results under VPNs that answer probes themselves, such as RethinkDNS** (#236). Where
  NetLens detects such a VPN, it no longer presents its answers as real:
  - LAN Scan and the port scan in a host's details run over Wi-Fi or Ethernet when the VPN lets
    them. Otherwise they do not run, so addresses are not all reported as devices or ports as open;
    the blocked port scan has a **Try again** button.
  - Port Scan does not run and saves nothing to History.
  - Ping warns that replies may be fake, in the notification and export too, and does not save the
    run to History. It checks again during a continuous run and as every run ends.
  - Traceroute shows no hops and saves nothing.
  - The home latency monitor, widget latency and Speed Test latency show no value. Speed Test still
    measures download and upload.
- The background device watch no longer records devices when its probes would go into an active VPN,
  whether or not that VPN answers them itself. The Devices screen says the last check was skipped.
- A LAN Scan that cannot avoid a VPN carrying the scanned range no longer files its results under
  your local network.
- An automatic LAN Scan with a VPN active now scans the Wi-Fi or Ethernet network instead of the
  VPN's own address range.

### Internal
- Added a reviewed diagnostics delivery workflow and stabilized resolver-setting tests in CI.

## [1.6.0] - 2026-11-28

### Added
- **DNS resolver setting.** Settings now lets you choose the resolver the DNS Lookup tool queries
  (an IP address; leave it blank for the 8.8.8.8 default). Invalid addresses are rejected with a
  message.
- **Speed tests in History.** Speed-test results now appear in the History timeline, in search and
  in a detail view, with their own filter chip. Clear All and the retention limit now include them.
- **Wi-Fi Audit reports Enhanced Open (OWE)** networks as their own finding, and reports WPA2/WPA3
  transition mode as an informational finding instead of passing it as WPA3.

### Changed
- Merging two devices now keeps both devices' tags and notes. Tags are combined (up to 12) and each
  note paragraph the kept device lacks is added when the result fits; anything that cannot be kept is
  shown in full before you confirm the merge.
- **Stricter Wi-Fi trust in the security score.** Only WPA3 and enterprise Wi-Fi count as trusted;
  plain WPA2-PSK and WPA2/WPA3 transition networks no longer do. The Wi-Fi encryption rating for
  transition networks is capped at 85 in the posture score and the widget; the overall score can be
  higher.
- History and network-change events older than 90 days are removed automatically when the app
  starts.

### Fixed
- Editing a device that was merged, or changed, while its details were open no longer loses your
  changes. The editor moves to the device it was merged into (or stays on the changed one) with your
  edits filled in where that device's details had not changed; any edit that would overwrite them is
  listed with what you typed. Nothing is saved until you review it and tap Save again.

### Security
- Device and service names announced on the network can no longer hide or reorder text with
  bidirectional-override or invisible characters, in the app or in exports. mDNS export fields are
  also flattened so a hostile name cannot forge extra service entries.
- A `netlens://feature/scan` link with a network range now only fills in the range; you start the
  scan yourself. Before, it began sweeping the range as soon as the link opened.

### Internal
- Device merges keep a bounded, on-device audit log. The baseline startup profile was regenerated.

## [1.5.1] - 2026-11-16

### Fixed
- LAN scans are now attributed to your Wi-Fi network while a VPN that cannot be bypassed (for example
  Tailscale) is running. Before, such scans were filed under the VPN tunnel or under no network, so
  scans started from a suggested-network chip had no network name. Scans already saved under the
  tunnel keep that attribution.

## [1.5.0] - 2026-11-15

### Added
- **Swipe right on an empty input to use its example.** Ping (`8.8.8.8`), Traceroute
  (`google.com`), DNS Lookup, WHOIS and TLS Inspector (`example.com`) and IP Calculator
  (`192.168.1.0/24`) now fill in their example value when you swipe toward the end edge of the
  empty field. TalkBack users get the same fill as a "Use example …" action.

### Fixed
- LAN scans started from a suggested-network chip are now attributed to the network you are on
  (with its name) instead of being filed under an unknown network. Chips for a VPN or another
  interface, and ranges that are not the network you are connected to, stay unattributed.
- `netlens://feature/{mdns,wifi,celltower,ipcalc,history}` deep links now open their screens; the router had no path for these destinations (`ipcalc` was listed as query-capable but unreachable). A unit test now fails if a `ToolDestination` has no deep-link path.

### Changed
- Devices recognize duplicates using stored identity evidence. Review possible duplicates to merge
  or mark them as distinct; automatic merging can be turned off in Devices.
- GitHub releases now attach the FOSS APK. The Google Play build remains a separate download.

## [1.4.0] - 2026-10-21

### Added
- **Devices keep the model reported over SSDP and let you correct a device's type, OS and
  model.** Your corrections are stored separately from what scans detect, so rescans never
  overwrite them; clearing a field shows the detected value again. Inventory search matches
  both, and the text exports now include type, OS and model.
- **The Inventory tab now puts identified devices first and tucks unidentified ones into one
  collapsed row.** After a scan most devices on a typical network have no name, vendor or
  type, and used to fill the list with identical "?" cards. They are now grouped under
  "N unidentified devices" (tap to expand); a device you named, tagged or annotated is never
  hidden, and searching shows matches directly.

### Fixed
- **Host detail now shows separate type and OS confidence after a port scan.** A strong
  port-derived OS (e.g. RDP) no longer makes a weakly guessed device type look just as
  certain, and a port scan that finds nothing new no longer resets confidence to zero.
- **LAN Scan and Devices screens now sanitize device-supplied text.** Hostnames, device
  types, OS guesses, vendors, mDNS service names and fingerprint evidence are flattened
  before display, so a hostile device cannot inject line breaks or control characters.
- **The host detail port scan now lists only open ports.** Closed and filtered ports used to
  fill the sheet with hundreds of rows ahead of the fingerprint; they are now summarized in a
  single line ("4 open · 890 closed or filtered of 894 scanned"), unnamed ports show just
  their number, and a finished scan with nothing open says so.

## [1.3.8] - 2026-09-14

### Changed
- Refined widget typography, spacing, signal display, and shortcut routing. The startup profile
  was regenerated.

### Fixed
- Dashboard and compact widget content no longer disappears in tight layouts. The 4×2 widget
  uses its full width, and the dashboard no longer draws a sparkline when there is too little data.

## [1.3.7] - 2026-09-06

### Added
- **Home-screen widget shortcut chips are now user-configurable.** The 4 chips were
  previously hardcoded (LAN/Ping/DNS/Portal); Widget Settings now has a "Widget Chips"
  checklist driven by the same favorites preference the Home screen's star toggle already
  uses, and Speed Test is now a selectable chip. Portal keeps its existing always-rendered,
  captive-portal-colored behavior.
- **LAN Scan and Devices now show a confidence score and the evidence behind each device
  classification.** Device type/OS guesses used to be "whichever signal arrives first
  wins" — a weak hostname guess could permanently block a far more reliable mDNS or SSDP
  signal that resolved moments later. Classifications are now scored by confidence and the
  stronger signal wins, with the score and supporting evidence (e.g. "mDNS: googlecast")
  visible in both detail sheets.

### Changed
- **Google Play Billing Library bumped to 8.0.0 and target API level to 36 (Android 16)**,
  to meet Google Play's compliance deadline for app updates. No user-visible change to the
  purchase flow.

## [1.3.6] - 2026-08-18

### Fixed
- **"Refresh now" in Widget Settings now actually refreshes.** It previously only repainted
  the home screen widget from whatever was already cached, without fetching anything new.
  In particular, turning off "Show public IP" and tapping Refresh now left the stale public
  IP on the widget instead of clearing it — you had to wait for the next automatic refresh
  (up to ~30 minutes). Refresh now correctly fetches fresh data and applies your current
  settings immediately.

## [1.3.5] - 2026-08-17

### Changed
- **Release APKs no longer embed Google Play's dependency metadata.** Android's build
  tooling silently adds an encrypted list of the app's dependencies to every APK, readable
  only by Google. F-Droid rejects binaries carrying it, so removing it is what allows
  F-Droid to verify our builds are reproducible and ship them signed with our own key.
  The Play Store bundle keeps its copy, which is what Play Console's SDK insights read.
  No user-facing behavior changes.

## [1.3.4] - 2026-08-17

### Added
- **Ping now shows lost packets.** Android's ping reports nothing at all when a packet gets no reply, so lost packets simply didn't appear — pinging an unreachable host showed an empty screen with no summary. Every packet that gets no reply now shows as a timeout row: a fixed run against a dead host lists all of its packets as lost with a 100% loss summary, continuous mode paints a timeout after a few seconds of silence instead of sitting empty, and packet loss feeds the live loss statistics and the notification. A reply that arrives late upgrades its timeout row in place.

### Fixed
- **Withdrawing the public-IP lookup consent now clears the cached IP from the home-screen widget.** Previously the widget kept showing the last public IP, network operator and country indefinitely after consent was revoked; a failed lookup with consent still granted keeps the last known values as before.
- **The widget's security grade can no longer get stuck after a clock change.** A saved security-posture score stamped in the future (clock rollback, restored backup) was treated as fresh forever and pinned a stale grade; it is now recomputed.
- **Device-supplied names are sanitized the moment they enter the app.** Names a device broadcasts about itself (mDNS, SSDP, NetBIOS, reverse DNS) are now cleaned of control characters before they reach any screen, the new-device notification, or the device database — previously only shared text exports were protected, and a hostile device could aim a crafted name at the other surfaces.

### Changed
- The home-screen widget logs an internal failure instead of silently rendering as empty, so "widget shows nothing" is diagnosable from a bug report.

## [1.3.3] - 2026-08-08

### Fixed
- **LAN Scan finding zero devices whenever a VPN was active** — this included on-device ad-blockers and private-DNS apps such as Blokada, NextDNS and AdGuard, which are all implemented as VPNs even though they don't feel like one. The scan failed silently, showing "0 devices" with nothing to tell you why, indistinguishable from an actually-empty network. LAN Scan now binds to your Wi-Fi or Ethernet connection directly, so it keeps working with a VPN turned on — and if it still can't reach the local network, it tells you that instead of just showing zero results.
- **Hardened LAN discovery against a malicious device on the network.** A device could previously supply a discovery URL that pointed the app at a different host than the one that answered, redirect that request onward again, or claim a hostname that let it forge extra rows in a shared or exported scan result. LAN Scan now rejects loopback and link-local addresses in these responses, keeps a discovery URL bound to the device that actually answered, refuses to follow redirects, and sanitizes device-supplied names before they reach an export.

### Changed
- **Faster app startup** — the baseline profile was regenerated against the current app.

## [1.3.2] - 2026-08-05

### Added
- **One-tap location for a LAN scan** — LAN Scan can now record where a scan was taken from your device's location instead of you typing coordinates. Tap "Use my location" and it fills in; if location is unavailable — indoors, or with the permission denied — it says so and the manual latitude/longitude fields are still there as a fallback. Uses the platform location provider, so it works on F-Droid and other builds without Google Play Services.

### Fixed
- **LAN Scan's "Inventory" tab label wrapping mid-word** on narrow screens, such as a foldable's cover display.

## [1.3.1] - 2026-08-03

> Documented retroactively on 2026-08-05. This release was tagged and published on
> 2026-08-03 without a CHANGELOG entry or an F-Droid changelog file, so the notes below were
> reconstructed from the `v1.3.0..v1.3.1` commit range rather than written at release time.

### Added
- **Saved LAN inventories** — a new Saved tab in LAN Scan keeps an immutable snapshot of a scan, separate from the rolling scan history that changes every time you re-scan. Save an inventory from a scan event, then copy, share or delete it later; deleting asks first, because it cannot be undone. A scan event can optionally record the coordinates where it was taken, which is useful when you scan the same subnet in more than one building.
- **Copy and share on VPN Status** — the tool now has the copy and share actions the other tools have. Copy is available to everyone; share is Pro, matching the rest of the app.

### Fixed
- **Deleting a saved inventory not working** — the delete action on a saved inventory did nothing, so a snapshot saved by mistake could not be removed.

### Changed
- **Faster startup** — the startup profile was regenerated against the current app. The previous one predated the 1.2.6 tag, so it knew nothing about the Wi-Fi survey, device tagging or launchable-services paths and could not speed them up.
- Several lists were hardened against the duplicate-key crash that closed the app during the first Wi-Fi survey capture in 1.3.0. These were latent rather than live — no reported crash — but the same shape of bug had already shipped once.

## [1.3.0] - 2026-07-31

### Added
- **Device tags and details** — inventoried hosts can now carry your own labels, a location and free-form notes alongside a custom name. Tags appear on the device rows in both Devices and LAN Scan's Inventory tab, a filter-chip row narrows the inventory to a tag, and search now covers tags, notes, location and custom names instead of just hostname and IP. Tagging a host from a scan jumps straight to it in Devices. Everything you type is stored separately from what the scanner discovers, so a later scan refreshes hostname/IP/vendor without touching your notes.
- **Wi-Fi coverage survey** — a Coverage tab in the Wi-Fi Analyzer for walking the house and finding dead spots. It samples the live connection continuously (not the throttled Wi-Fi scan, so readings keep up with walking pace), shows a live signal meter with a trail of recent readings, and captures a named spot from a short burst of samples so a room is judged on several seconds of signal rather than one twitchy reading. Captured spots are drawn as a ranked coverage map with the weak ones called out, each spot recording which access point served it — useful for spotting a room being held by the wrong mesh node. Surveys are saved so you can re-walk after moving a router and compare.
- **Open discovered services** — open ports that map to something the phone can actually launch are now tappable in the LAN Scan host sheet and the Port Scan results. A web server opens in the browser, SSH/Telnet/VNC/RDP hand off to a terminal or remote-desktop app, and SMB/FTP to a file client. Ports with nothing to hand off to (databases, caches) stay non-tappable, and if no app is installed for a scheme NetLens says so rather than failing silently.

### Fixed
- **"Scan this host" opening an empty port scanner** — sending a host to Port Scan from LAN Scan or DNS left the field blank, so the action appeared to do nothing and you had to retype the address. The host now arrives filled in, and it survives a rotation, a fold, or the system reclaiming the app in the background — including when you've since edited it, which previously could be overwritten by the address you originally arrived with.
- **Hostnames with underscores being rejected** — names like `my_nas` are not legal in public DNS but are ordinary on a home network, and mDNS service names use them by design. NetLens treated them as invalid and refused to scan them, hiding hosts that work perfectly well.
- **A lost Wi-Fi survey capture disappearing without trace** — if the signal dropped part-way through capturing a spot, the capture was discarded and the notice explaining why cleared itself a moment later, leaving no capture, no error and no spot. Since roaming between mesh nodes mid-walk causes exactly that, spots could vanish silently during a survey. The notice now stays until you act on it.
- **HTTP Test doing nothing for IPv6 addresses** — the shortcut from a Port Scan result to the HTTP tester produced a malformed address for IPv6 hosts and opened the tool blank.
- Addresses handed from one tool to another are now validated before they reach the destination's input field. Device names come from the devices themselves, so a hostile machine on the network could previously supply one that changed which address a follow-up action pointed at.

## [1.2.6] - 2026-07-27

### Added
- **Richer 4x2 widget** — the largest widget now leads with your security grade and its top issue, shows your ISP or carrier under the WAN IP (when IP info is enabled), and reports device count and Wi-Fi encryption. It previously repeated what the 4x1 already showed at a larger size.

### Changed
- **Faster app startup** — a baseline profile is now bundled with the app, so the code paths used during launch are compiled ahead of time instead of being interpreted on first run.

### Fixed
- **Widgets drawing the wrong layout** — a home screen widget could render a different size's content (a 4x2 showing the compact 2x1 layout), and a 4x1 could drift into the same state over time. Refreshes were dispatched by widget class through a mapping Android keeps internally, which degrades for widgets placed under earlier builds; they are now dispatched per widget provider, which cannot cross-map. Affected widgets repair themselves on their next refresh — no need to remove and re-place them.
- **Widget text overflowing at large font sizes** — with the system display size turned up, the 4x2 widget clipped labels and pushed whole sections off the card. Widget text is now pinned to its design size, matching how the system clock and weather widgets behave.

## [1.2.5] - 2026-07-20

### Added
- **Devices** — a new tool that keeps a persistent inventory of everything seen on your network. Devices you've identified can be given custom names, marked known, and browsed or searched long after a scan finishes, instead of the results disappearing when you leave LAN Scan. First-seen and last-seen times are shown per device.
- **Background network watch** (Pro) — mark your home Wi-Fi as watched and NetLens periodically re-scans it in the background, sending a notification when a new device joins, even while the app is closed. A network is identified by its gateway's MAC address (not its name), so the watch only runs on the networks you chose and never needs background location access. Scan frequency is configurable (15 minutes to 6 hours). If notifications are turned off, the watch settings surface a prompt so alerts don't silently fail.
- **Speed test data-use warning** — on a metered/cellular connection the speed test now confirms before running, since the improved test can move a significant amount of data on fast links.
- **App version in Settings** — Settings now has an About section showing the installed version and build number.

### Fixed
- **Speed test accuracy** — results were far below reality on fast connections. Download reported 0 because each stream requested more data than the test server allows in one request; upload and latency read roughly one-third and many times too high. The test now runs multiple parallel connections over a fixed time window and measures steady-state throughput after warm-up (matching browser and commercial speed tests) over a faster network stack with connection reuse and HTTP/2, and reports latency as the time to open a connection rather than a full HTTPS request. Download, upload, and latency now track a browser-based reference on the same link.
- **General responsiveness** — several sources of UI jank were removed: LAN Scan no longer rebuilds and re-sorts the whole device list on every single discovery during a sweep, the home screen no longer redraws entirely once a second while the latency monitor is running, and Wi-Fi and Devices screens avoid recomputing their lists on unrelated updates. App startup was also unblocked from doing encrypted-storage and background-work setup on the main thread, and screens can now skip redundant redraws.

## [1.2.4] - 2026-07-13

### Fixed
- LAN Scan's Inventory tab now correctly accumulates devices that don't have a resolvable MAC address, instead of silently dropping them every scan. Devices found only via mDNS/SSDP, or absent from the on-device ARP table, previously never persisted to inventory no matter how many times they were seen; they're now tracked by IP and upgraded automatically once a MAC address resolves.

## [1.2.3] - 2026-07-12

### Fixed
- Build no longer requires an exact JDK 17 installation. A pinned Gradle Java toolchain caused F-Droid's buildserver (which only has JDK 21 available and disables toolchain auto-provisioning) to fail with "Cannot find a Java installation... matching languageVersion=17"; the app still compiles to Java 17 bytecode, but Gradle now uses whichever JDK is already running it instead of requiring an exact match. No user-facing changes.

## [1.2.2] - 2026-07-11

### Changed
- Launcher icon and Play Store feature graphic redesigned to match the app's paper & ink theme — both were still on the pre-redesign dark navy/teal-cyan branding. The launcher icon keeps its original magnifying-glass mark, recolored onto the app's accent-teal/card-white button styling; the feature graphic is rebuilt on the current palette and typography, including the app's signature stamp-chip motif.
- Play Store screenshots refreshed to show the redesigned dashboard (light and dark), the new Settings screen, and a Ping results screen; also corrected to Play's required aspect ratio and format (previous captures would have failed upload validation).

## [1.2.1] - 2026-07-11

### Fixed
- Release build would fail under F-Droid's reproducible-build tooling, which strips signing configuration before building from source; the release build type now tolerates a missing signing config instead of throwing

## [1.2.0] - 2026-07-11

### Added
- App Settings screen with a manual light/dark theme override (follows the system setting by default)
- Redesigned dashboard home: a security-posture hero card with a plain-language status line, live metric tiles (latency with sparkline, VPN detection, local IP/gateway), and an expandable latency detail card
- Per-endpoint latency threshold in Endpoint Monitor with a new amber "Slow" state; endpoint cards now show real reachability (Up/Slow/Down) from the latest check instead of only whether monitoring is enabled
- 4×2 home-screen widget shows a latency sparkline built from the last 12 refresh samples

### Changed
- Complete visual redesign on a new "paper & ink" palette with Space Grotesk display typography and one consistent three-state status language (teal = normal, amber = attention, red = alert) across every screen and widget
- All four home-screen widgets follow the system light/dark theme and share the app's palette; decorative emoji replaced with text labels
- Wallpaper-based dynamic color removed — it silently overrode the app palette on Android 12+ and broke status-color consistency
- Home tool grid is adaptive and shows more columns on wide screens
- Widget settings simplified: the appearance options (color, opacity, text size, corner radius) had no effect on rendered widgets and were removed; the screen now offers the public-IP consent toggle and a manual refresh action
- Dense technical screens reorganized: section titles on IP Info and Cell Tower cards, Network Log toolbar reduced to one primary action with an overflow menu, and tabular figures stop live numbers from jittering in Ping and Speed Test
- Widget deep links to Wi-Fi Audit, Speed Test, and network scan open their real screens instead of falling back to home

### Fixed
- Wi-Fi Audit finding-dismiss button was below the minimum touch-target size
- Endpoint Monitor status is no longer conveyed by color alone (visible Up/Slow/Down/Paused labels for screen readers and color-blind users)
- Widgets render rounded corners on Android 10 and 11

### Internal
- Design tokens centralized in `core:ui` (single palette source, theme-aware status colors, shared stat/chip components); zero hardcoded colors outside the token layer
- Room database v11 migration adding `monitored_endpoints.latencyThresholdMs`
- New unit tests for widget color mapping and latency history, monitor status logic, widget settings, and theme preferences

## [1.1.3] - 2026-06-29

### Changed
- Renamed the application ID and package from `com.ventoux.netlens` to `com.ventouxlabs.netlens`. **This is a new app identity:** existing installs of `com.ventoux.netlens` will not update in place — F-Droid and Google Play treat the renamed build as a separate app, so moving to it requires a fresh install.

### Internal
- Repaired stale unit tests in the IP Info, Security Posture, and Traceroute modules that had drifted from their current ViewModel constructors and no longer compiled
- CI now runs the library modules' `testDebugUnitTest` alongside the app's `testFossDebugUnitTest`; ~460 previously-unexecuted unit tests now gate every change
- Refreshed the architecture and feature codemaps

## [1.1.2] - 2026-05-18

### Fixed
- 4×1 widget Ping and DNS chips appeared inert because their callbacks refreshed only the 4×2 widget after writing results — replaced inline measurement with deep-links to the full Ping and DNS feature screens
- Restore the missing `androidx.compose.ui.graphics.Color` import in LAN scan host detail (regression from the design-system refactor)

### Changed
- Widget Portal chip opens Wi-Fi Settings (where Android surfaces the native "Sign in to network" affordance) instead of launching Chrome on Apple's captive-portal probe URL
- Widget Ping chip pre-fills `8.8.8.8` so a single tap measures latency without typing
- Widget DNS chip opens DNS Leak Test instead of DNS Lookup

### Internal
- Extracted shared design tokens (`StatusColors` palette + `Spacing` scale) into a new `:core:ui` module, removing 50+ inline color literals across port-scan, IP info, and LAN host detail screens
- Captured the design system in a new `DESIGN.md` at the repo root

## [1.1.1] - 2026-05-10

### Security
- Encrypt the user-supplied AbuseIPDB API key with EncryptedSharedPreferences; one-shot migration from prior plaintext DataStore storage (#79)
- Disable Android Auto Backup (`allowBackup="false"`, `fullBackupContent="false"`) so `adb backup` cannot exfiltrate DataStore or SharedPreferences (#79)
- Fail closed when EncryptedSharedPreferences cannot initialize for billing; Pro state no longer silently downgrades to plaintext (#79)
- Drop `BROWSABLE` from the `netlens://feature/*` deep-link intent filter; first-party widgets and the QS tile keep working, browsers and other apps can no longer auto-launch feature screens (#80)
- Defense-in-depth `--` argv separator before the host argument in ping and traceroute (#79)
- Pin Gradle wrapper distribution by SHA-256 to verify the binary, not just the URL origin (#80)

### Changed
- Explicit `isDebuggable=false` / `isJniDebuggable=false` on the release build type (#80)
- R8 keep rules for Tink errorprone annotations and dnsjava JDK SPI declarations to silence release-build warnings (#80)

## [1.1.0] - 2026-05-04

### Added
- Cell Tower module — serving cell metrics, neighbors, and signal strength
- Wi-Fi Audit module — security audit on join with WPS / weak-cipher detection
- DNS Leak Test module — detect DNS queries escaping the configured resolver
- Visual traceroute with hop geolocation
- Connected devices inventory with new-device alerts
- Persistent latency monitor with rolling chart on home screen
- Host detail screen with risk-classified port scan and JSON export
- IP reputation check via AbuseIPDB
- Comprehensive network change log with timeline view and filters
- Security posture score with persistence, factor navigation, and widget integration
- Quick Settings tile showing security posture score
- Speed test sparkline history chart
- Port scanner risk severity badges and descriptions
- 4×1 widget variant (WAN/LAN/VPN/flag/RSSI/link-speed/ping/captive-portal/IPv6)
- 4×2 widget variant with DNS/routing status row and quick-launch tool chips
- Refresh button and adaptive fill for 4×1 and 4×2 widgets

### Changed
- Replaced ip-api.com with IPinfo API for public IP intelligence
- Equalized home screen tool grid card heights within each row

### Fixed
- Port scan stale ref, O(n²) allocation, risk classifier, and dedup
- Widget consent bypass, country name mapping, and cache safety
- Race conditions and error handling in latency monitor
- Widget concurrency and cancellation issues

## [1.0.1] - 2026-04-25

### Changed
- Renamed application package from `us.beary.netlens` to `com.ventouxlabs.netlens`
- Added Play Store phone screenshots

## [1.0.0] - 2026-04-25

### Added
- 13 network diagnostic tools: Ping, Traceroute, DNS Lookup, LAN Scan, Port Scanner, WHOIS, TLS Inspector, HTTP Tester, mDNS Browser, Wake-on-LAN, IP Info, Endpoint Monitor, and Network Log
- Continuous ping mode with foreground service and live statistics
- Custom IP range support for LAN scan
- LAN device discovery via mDNS (replacing ARP/MAC)
- Scan history with search, filtering, and unified timeline
- Categorized dashboard home screen
- Home screen widget with configurable pages and tap deeplinks
- Material 3 light and dark theme support
- SSRF protection on all network operations
- Input validation hardening across all tools
- F-Droid build recipe and reproducible build configuration
- GitHub Actions CI/CD pipeline with automated releases
- Unit tests with JUnit 5, Turbine, and kotlinx-coroutines-test

### Fixed
- DNS lookup crash and network error handling on Android
- IP Info serialization error (switched to HTTP API)
- AGP 8.7.3 NPE resolved by upgrading to Gradle 8.14 / AGP 8.9.0
- Widget security vulnerabilities closed

[Unreleased]: https://github.com/bearyjd/netlens-android/compare/v1.10.0...HEAD
[1.10.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.10.0
[1.9.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.9.0
[1.8.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.8.0
[1.7.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.7.0
[1.6.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.6.0
[1.5.1]: https://github.com/bearyjd/netlens-android/releases/tag/v1.5.1
[1.5.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.5.0
[1.4.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.4.0
[1.3.8]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.8
[1.3.7]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.7
[1.3.6]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.6
[1.3.5]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.5
[1.3.4]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.4
[1.3.3]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.3
[1.3.2]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.2
[1.3.1]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.1
[1.3.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.3.0
[1.2.6]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.6
[1.2.5]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.5
[1.2.4]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.4
[1.2.3]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.3
[1.2.2]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.2
[1.2.1]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.1
[1.2.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.2.0
[1.1.3]: https://github.com/bearyjd/netlens-android/releases/tag/v1.1.3
[1.1.2]: https://github.com/bearyjd/netlens-android/releases/tag/v1.1.2
[1.1.1]: https://github.com/bearyjd/netlens-android/releases/tag/v1.1.1
[1.1.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.1.0
[1.0.1]: https://github.com/bearyjd/netlens-android/releases/tag/v1.0.1
[1.0.0]: https://github.com/bearyjd/netlens-android/releases/tag/v1.0.0
