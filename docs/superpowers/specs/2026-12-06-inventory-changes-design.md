# Inventory changes and alert history (roadmap item 2): design

Date: 2026-12-06
Status: Approved with the recommendations; slices 1–3 implemented.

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
available, weak ones included, with the network label. Slice 2 asks users to confirm a matching
weak-key pair came from the same network. A missing key blocks comparison, including when a VPN
prevented attribution even though the scan found LAN hosts.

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

Both must have the same recognized `networkKey` and the same normalized subnet. A weak `l3:` match
also requires explicit confirmation. **Old snapshots therefore cannot be compared.** The screen says
why. Two copies of the same scan cannot be compared.

### Matching, in order

1. A shared, unique universally administered MAC, the only strong identifier stored in snapshots.
2. Same IP and nothing contradicting it: reported as "same address", not as a confirmed device.
3. Otherwise unmatched.

An identifier claimed by more than one row on either side matches nothing.

### Results

| Result | Rule |
|--------|------|
| Address changed | Identifier match, different IP |
| New in later scan | Unmatched in later, has a strong identifier, and the earlier scan is `complete` |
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
- Merges retarget existing alert rows to the survivor without rewriting their historical text.
  Deleting a device removes its alert rows, including those of devices merged into it, even if the
  separate merge log has been pruned. Clearing the inventory empties the alert table.
- Deferred: `alertsMuted` is not added in schema v22. Revisit only if an existing row can alert again.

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

### Combined phone check (debug app only)

On December 7, a separate test package migrated a copy of the Pixel's v21 debug database to v22.
The integrity check passed; all 3 scan events, 2 saved snapshots and 40 known devices matched, and
alert history started empty. This verifies migration on the copied database, not a package update.
The existing debug and release app data were untouched.

On December 11, a Pixel 10 Pro Fold ran steps 2 to 4 below on the test package, with
notifications denied. Step 1 was not run: the debug app uses a different signing key and cannot be
updated in place without wiping its data. Step 2 showed the weak-key confirmation only with the VPN
off; with it on, saved scans have no network record and the comparison says so. The “Address
changed” case needs a device with a visible universal MAC that changes address, and was not
exercised. See the [device pass](../../handoffs/unreleased-review-2026-12-07.md#pixel-10-pro-fold-pass-december-11).

1. Upgrade the v21 debug app in place to v22. Verify the existing saved scans and device inventory
   remain visible, and that alert history starts empty.
2. Compare two different scans from the same network. Verify the confirmation for a weak network key
   and the explanation for a scan without a key. If a device with a visible universal MAC changes
   address, verify it appears under “Address changed”. A missed device is never shown as removed.
3. With notifications denied, discover a device not already in the debug inventory. Check that an
   alert appears in Devices → Alert history, its row opens the device, and rescanning doesn’t add
   another alert. Delete the test device and verify its alert is removed.
4. In LAN Scan, verify the smart suggestion shows the current Wi-Fi subnet. Swipe across the
   suggestion to fill it and start once; a vertical scroll or short swipe should not start a scan.
   Verify the equivalent tap action and that a manually entered range is left alone.

## Decisions needed

1. Accept that existing saved inventories cannot be compared? Recommended: yes. The alternative is
   guessing the network from the subnet.
2. Defer muting as above? Recommended: yes.
3. Start with slice 1?
