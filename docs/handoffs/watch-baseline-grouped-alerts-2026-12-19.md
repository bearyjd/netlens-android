# Watch baseline and grouped alerts (2026-12-19)

Branch `feat/watch-baseline-grouped-alerts`. Tried on a Pixel 8 Pro (see Device check below).

## Problem

`DeviceInventoryRepositoryImpl.persistScan` called `NewDeviceNotifier.notify(device)` once per new
row, and the notifier posted one notification per device. The first background sweep of a newly
watched network (or any fresh install) therefore alerted for every device on the network, and a busy
network raised a burst each run.

## What changed

- `NewDeviceNotifier.notify(device)` is replaced by `notifyNew(devices)`. The repository collects
  the rows that get an alert row (new devices and newly inserted identifier-conflict rows, exactly the
  set that fired before) in a per-scan list and calls `notifyNew` once, after the scan is persisted
  (in a `finally`, so a scan that fails midway still announces rows it already recorded). It is not
  called when the list is empty. Re-seen devices and merges never join the list.
- `NewDeviceNotifierImpl`: one device keeps the old title and text. Several give a plural title
  ("N new devices detected"), an `InboxStyle` list of at most 4 names, and "+N more". Every part
  (name, vendor, IP fallback) goes through `DisplayText.flatten`, is capped at 40 characters
  (never splitting a surrogate pair) and is passed as an argument, never as format text, so a name
  cannot forge a line. Fixed notification id, so the next run replaces the previous one (this also
  means two single-device runs replace each other; before, each device had its own id). Tap opens
  `netlens://feature/devices`. The `POST_NOTIFICATIONS` check is unchanged.
- Alert history (`device_alerts`) is unchanged: one row per device.
- Shared fake: `RecordingNewDeviceNotifier` moved from `core/scan/src/test` to `core:scan-testing`
  and gained `batches` (one entry per `notifyNew` call); `notified` is still the flat list. The
  private copy in `feature/lanscan` `DeviceInventoryTest` was removed in favour of it.
- `DeviceSightingDao.hasAnyForNetwork(networkKey)` (a query only, no schema change) and the fake.

## Baseline definition

A scan is a baseline when `networkId != null` (a watched sweep) and no device has ever been
sighted under the scan's canonical network key (`device_sightings.networkKey`). The check is made
before anything of the scan is written. A baseline scan records devices, sightings and identifiers
as usual but writes no alert rows and does not notify.

Why sightings, not "no device with `known_devices.networkId = this id`": `networkId` on a row is
overwritten by whichever watched sweep saw the device last, so with two watched networks sharing a
device, network A could appear to have no devices again after B swept, and A would be baselined a
second time (suppressing real alerts). Sightings are keyed by (device, network key), so they are
independent per network, survive remove and re-watch (new row id, same key), and are not touched by
other networks. Because the key, not the row id, is what counts, no schema change and no Room
migration 24 to 25 is needed; the new DAO query uses the existing table.

## Edge cases

- Foreground scan first, watch later: sightings already exist under the key, so the first watched
  sweep is not a baseline and alerts only for devices genuinely new to the inventory.
- Remove and re-watch (new row id): same key, sightings exist, no baseline, no flood.
- Zero devices answered: `persistScan` returns early before anything is written, so the baseline is
  not used up. The next sweep that finds devices is still a baseline.
- Two watched networks sharing devices: independent (see above).
- A sweep that fails midway: the rows written before the failure leave sightings, so the next sweep
  is not a baseline and the devices the failed sweep never reached alert (grouped into one
  notification). Accepted: a partial baseline is rare, and the alternative (a stored flag) needs a
  migration.
- The user deletes every device: sightings cascade-delete, so the next watched sweep is a baseline
  again. Same as a fresh install.
- A foreground scan (`networkId == null`) is never a baseline.
- "Someone who never turns on Watch gets no new-device notifications from scans they run" is not
  enforced in the repository. `POST_NOTIFICATIONS` is only requested when Watch is turned on, and the
  notifier's permission check silently drops the post otherwise. That check is kept as it was.

## Not changed

The notification channel (`new_device_detected`, `IMPORTANCE_DEFAULT`, name, description) is
unchanged. A quieter channel needs a new channel id and a user-visible migration of the setting; it
is left out on purpose.

## Tests

- `core:scan`: `InventoryGroupedNotifyTest`, `InventoryBaselineTest`, `NewDeviceNotifierImplTest`
  (Robolectric, added the `netlens.android.robolectric` plugin to `core:scan`).
- `feature:devices` `WatchRunnerTest`: baseline end to end through `WatchRunner` with the real
  repository.

## Device-only (not verified)

How the grouped notification looks on a real shade (InboxStyle, collapsed text, the sub text),
that a second run replaces the first, and that the first sweep of a newly watched network is silent
on a phone. JVM tests cannot show any of that.

## Device check (Pixel 8 Pro, API 37, 2026-12-19)

On a freshly cleared test package with notifications granted: turning Watch on and watching the
network recorded 40 devices, wrote no alert rows and posted no notification (database and
`dumpsys notification` both checked). The next background run found two devices that had joined the
network and posted one InboxStyle notification, "2 new devices detected", with the fixed id and the
two names in direction isolates; the database then held 42 devices and 2 alert rows. No crash or ANR
in the log. The package's data and notification permission were cleared afterwards.

Not tried: the look of the notification in the shade, a later run replacing an unread one, a failed
first sweep, and removing and re-watching the network on the device.
