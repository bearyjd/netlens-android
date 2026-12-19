# Watch by identity, 2026-12-19

N4 PR4. "Watch this network" now works on a phone where `/proc/net/arp` is unreadable (Pixel 8 Pro,
API 37: `currentGatewayMac()` is always null, so the button always said "Can't watch this network").
Builds on #342 (key predicate and parser), #343 (`GatewayIdentityProbe`, `NetworkIdentity.probeGatewayKey()`)
and #344 (`watched_networks.identityKey`).

## Design

- Identity is a gateway TLS key proven by a handshake (`gw-id:tls_key_sha256:...`), never `l3`, SSID or BSSID.
  A clear refusal beats any `l3` fallback.
- `NetworkKeys.build(..., gatewayProof)`: the proof is used only when no scanned `gw-id` exists. One
  rule in foreground and background: a scanned proven `gw-id` wins, else the probe key. Two different
  `gw-id`s therefore never appear for one network, so `currentIdentity` cannot turn inconsistent and null.
  The proof is re-read through `NetworkKey.parse`; anything else is dropped.
- `DevicesViewModel.watchCurrentNetwork`: no subnet -> `devices_watch_unresolved`. Keys from
  `currentNetworkKeys()`; with no strong key and no readable (but unusable) MAC, `probeGatewayKey()` is
  called once. No identity -> `devices_watch_no_gateway_proof`, nothing written, no alias registered.
  Otherwise a confirm dialog (`DevicesUiState.watchConfirm`) names the network (SSID, else subnet, via
  `NetworkKeys.label`, so flattened); a `gw-id` adds a line that the router is recognised by its
  certificate. Only `confirmWatch()` registers the alias (`canonicalize`) and writes the row, with the
  strong key as observed. Cancel writes nothing. Re-watching replaces the one row (same identity key).
  The MAC path is unchanged apart from the dialog and never probes.
- `WatchRunner.sweep`: enabled rows are loaded first; none means `NotWatched` with no network I/O. With
  no strong key, a probe is made only if the current subnet equals the subnet of an enabled row whose
  `identityKey` parses as a `gw-id`; once per sweep; and not when a VPN carries the range (the sweep is
  skipped by VPN before the probe, so a LAN-bound connection does not enter the tunnel). A `gw-id` row
  matches only if its canonical key equals the current identity AND its subnet equals the current
  subnet: `l3` is an extra conjunct, never a grant. The rebuilt keys go to `persistScan`, so the sweep
  is attributed to the row. Both VPN guards around the sweep are unchanged. ARP-readable phones: path
  unchanged, no probe.
- A sweep with no enabled rows now reports `NotWatched` even when the gateway is unresolved (it used to
  say `NoGateway`); both record the same "not on a watched network" status.

## Owner sign-off

The 2026-11-08 plan reserved a background handshake in the lite sweep as an owner decision. The owner
approved it: probe only when needed, cached, at most once per sweep.

## Spike result and what is not measured

Measured on one home router: self-signed RSA certificate, the same key hash on two fetches, valid to 2027-03.

Not measured: model-wide shared certificates (two units of one model may present the same key, which
would make their networks indistinguishable), stability across a router reboot or firmware update,
and any other router. A certificate renewal with a new key would make a watched network stop matching
until it is watched again.

## Device check (Pixel 8 Pro, API 37, 2026-12-19)

Done, with the home router (self-signed certificate) and the ARP table unreadable: Watch this network
probed the router and showed the dialog with the certificate wording; Cancel wrote nothing; Watch
stored the network; a background run recognised it, recorded its devices and set "last checked". With
the stored key changed to another valid key, or the right key but another address range, the run was
"not on a watched network" and recorded nothing, and "last checked" stayed at the earlier time. After
restoring the row, the next run matched again. A database upgrade from v23 with old-format rows was
checked separately (#344). No crash or ANR in the log.

Not tried, and why: a router without a self-signed certificate on 443 (the refusal message), since only
one router was available; a VPN, since none could be started; a second router or a reboot, so shared
certificates and key stability remain unmeasured; the sweep's attribution of devices to the row id was
seen only through the recorded devices, not in the database.
