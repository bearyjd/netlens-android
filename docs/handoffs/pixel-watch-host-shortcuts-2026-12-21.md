# Pixel 8 Pro, API 37, 2026-12-21

Tested master d6af66c2 as FOSS debug using only the isolated phonecheck8 package.
The device's network name, addressing, clipboard and inventory are omitted.

## Watch

- Cancel returned to the off state. Confirming the named certificate-based watch
  brought up the notification rationale, then the Android prompt on Continue.
  Denial left checks running with the settings shortcut. The first sweep stored
  30 sightings and zero alerts. Advanced offered 15 min, 30 min, 1 hour and 6 hours.
- Off/on resumed without another network dialog. Granting the notification
  prompt worked. That sweep reached 39 devices and nine alerts.
- With the app stopped, replaced only the test watch identity with a different
  valid certificate key. A new run showed the failed verification time, kept
  the last successful time and left 39 sightings and nine alerts unchanged.
- Simulated an ARP-era watch in test data by assigning a synthetic MAC key,
  moving the 39 sightings to that key and clearing the test aliases. The next
  run could not verify. Re-watch showed both labels. Cancel retained the MAC.
  Confirmation preserved ID, creation time and enabled state, replaced the
  identity with the certificate key and linked it to the old sightings root.
  The following run swept successfully. One root, 39 sightings and nine alerts.
  No real certificate rotation, firmware change or OS upgrade was performed.

## Ping and Quick Settings

- A loopback link prefilled Ping. A manual four-packet run completed. Save
  proposed the host. Open left one history entry, Open and run produced a
  second and History Re-run a third, all on loopback.
- Diagnosis showed a passive verdict. Add opened the Android tile-size picker.
  The large Check connection tile showed Internet confirmed before and after
  tapping it. Removed only this test tile and verified its absence.
- Not exercised on hardware: Paste with personal clipboard contents, DNS/TLS
  and traceroute runs, VPN, captive portal, Doze, billing or a second launcher.

## Shortcut failure

All four explicit links worked. Android registered the four shortcuts but
dumpsys shortcut showed each intent's component targeting a literal @number.
Robolectric's Intent.parseIntent resolved the string, hiding the error. The
test now checks the raw compiled attribute too. Against the original build it
failed with the same @number. Generate literal packages per variant before AAPT.

## Fix verification and cleanup

On the corrected build all four registered components pointed to the installed
test package. With a temporary launcher label in the throwaway build to distinguish
two NetLens icons, long-pressed the test icon in the Pixel app drawer and opened
each shortcut. Diagnosis showed the passive check. Ping had an empty host.
LAN Scan and Speed Test stayed at their Start buttons.

Both debug test suites passed the raw attribute check. All five gate tasks
passed on rerun after clearing generated build outputs to recover local disk
quota. Both release resource-generation tasks emitted the production ID.
One earlier local Robolectric run crashed loading native ICU data. That run
did not count as a regression failure. Re-running the old XML in the clean
worktree produced the expected assertion failure before restoring the fix.

Reinstalled the corrected APK with the normal label. Cleared phonecheck8,
verified no test database, no notification permission and no test tile. Private
DNS and global proxy remained null, accelerometer rotation 1. No screenshots
taken. No phonecheck8 entry in the crash buffer. The other app was untouched.
