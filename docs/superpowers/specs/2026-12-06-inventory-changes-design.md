# Inventory changes and alert history (roadmap item 2): design

Date: 2026-12-06
Status: Approved with the recommendations; slice 1 implemented.

**Corrections from the slice 1 review (these override the text below).**

- Scanners never fill `LanDevice.identifiers`, so snapshots record none. The only identity is the MAC
  (usually unavailable) and the IP. "Address changed" cannot be detected for most devices until a
  scanner produces identifiers.
- `complete` means no problem was detected, not that the scan was whole: mDNS, SSDP and single-ping
  errors are swallowed. "Not seen" must stay a hint.
- Subnets are stored with the phone's own address on automatic scans; compare them normalised.

**Correction found while implementing slice 1.** The strong network key needs the router's MAC, which
comes from the ARP table that Android denies. On current phones most scans will only get the weak `l3:`
key (router IP plus range), which two networks can share. Slice 1 therefore records the best key
available, weak ones included, with the network label. Whether a weak-key pair may be compared (for
example only when the labels also match, or after the user confirms) is **open and must be decided
before slice 2**. The "same non-null `networkKey`" rule below is not sufficient on its own.

## Goal

1. Compare two saved snapshots of the same network: what is new, what was not seen, what changed address.
2. Review past new-device alerts in Devices, and mute repeat alerts for a known device.

Comparisons are read-only. The app must not claim a device left or arrived when it cannot tell.

## What the current data cannot answer

| Gap | Today | Effect |
|-----|-------|--------|
| Which network | History and saved inventories keep only the subnet; `ssid` is written as null | Two homes on 192.168.1.0/24 look identical |
| Which device | `ScanSnapshotDevice` has IP, hostname, MAC and no identifiers. Android usually gives no MAC | A device that changed IP looks like one gone and one new |
| Whether the scan was whole | Cancelled scans are not saved, but a scan with a failed stage, or one carried by a VPN, is | A short list looks like departures |
| What was alerted | Notifications are posted and forgotten | No history to review |

## Part 1: comparison

### Record more at scan time (schema v21, additive)

- `history_lanscan` and `lan_scan_inventories` gain `networkKey TEXT NULL` (only when the scan is
  attributed under the existing rule), `networkLabel TEXT NULL` and `complete INTEGER NULL`.
- `complete` is true only when no stage failed, the scan was attributed, and it covered the whole range.
- `ScanSnapshotDevice` gains `identifiers`, defaulting to empty so old JSON still decodes.
- Promoting a history event to a saved inventory copies the new fields.

Old rows are never backfilled.

### Which snapshots can be compared

Both must have the same non-null `networkKey` and the same subnet. **Old snapshots therefore cannot be
compared.** The screen says why.

### Matching, in order

1. A shared identifier that the identity resolver already treats as strong.
2. Same IP and nothing contradicting it: reported as "same address", not as a confirmed device.
3. Otherwise unmatched.

An identifier claimed by more than one row on either side matches nothing.

### Results

| Result | Rule |
|--------|------|
| Address changed | Identifier match, different IP |
| New in later scan | Unmatched in later, and has a strong identifier |
| Not seen in later scan | Unmatched in earlier, has a strong identifier, and the later scan is `complete` |
| Cannot tell | Unmatched without a strong identifier, or the relevant scan is incomplete |

Wording is always "not seen", never "left": a sleeping phone does not answer.

Expect "cannot tell" to be common. In one real /24 about 30 of 35 hosts had no name, vendor or MAC. The
screen groups those under one collapsed row with a count.

### Where

A pure comparison function in `core:scan`; the screen in `feature:lanscan`, on the Saved tab: pick two
inventories. History events are out of the first slice. Display text goes through `DisplayText.flatten`.

## Part 2: alert history and muting (schema v22, additive)

- New table `device_alerts`: id, deviceId, time, kind (new or identity conflict), and the name, IP and
  vendor as shown. No foreign key, so a merge or delete cannot silently erase it. Capped at 200 rows.
- Written where `notify` is called today, whether or not Android allowed the notification.
- Devices gains an alert list. Tapping a row opens the device if it still exists.
- Deleting a device removes its alert rows, including those of devices merged into it. Clearing the
  inventory empties the table.
- `known_devices` gains `alertsMuted`, a user-authored column: only the detail sheet writes it, with the
  same only-if-unchanged guard, and a rescan never does. A merge keeps it muted only if both rows were.

### An open question about "repeat alerts"

From the code read, a notification is posted when a row is first created (or for a new identity
conflict). An already known device does not appear to alert again. The repeats a user sees are likely the
same physical device getting a new row, for example after a new random address, and muting the old row
cannot stop those. So muting as the roadmap describes it may do nothing.

Recommendation: ship alert history without muting, then add muting only if repeats from an existing row
are found.

## Slices

1. Record `networkKey`, `complete` and identifiers (v21). No visible change. Ship early so comparable
   snapshots start accumulating.
2. Comparison function and screen.
3. Alert history (v22).
4. Muting, only if justified.

Each slice gets a migration test where it changes the schema, and an adversarial review.

## Tests that matter

- Incomplete later scan reports nothing as "not seen".
- Same device on a new IP is "address changed", not new plus gone.
- Two networks with the same subnet cannot be compared.
- Old snapshot JSON still decodes.
- Hostile names cannot add rows or reorder the display.

Device check: two real scans of one network, with one device switched off and one given a new address.

## Decisions needed

1. Accept that existing saved inventories cannot be compared? Recommended: yes. The alternative is
   guessing the network from the subnet.
2. Defer muting as above? Recommended: yes.
3. Start with slice 1?
