# Re-watch a saved network when ARP becomes unavailable

A same-subnet legacy MAC watch with only a layer-3 hint now reports failed
verification without probing or scanning. After that status, enabled MAC rows
offer Re-watch. The status is global, so the action checks the selected subnet
and missing MAC before asking for a certificate. The latest run also supersedes
the older VPN flag, which remains a fallback for installations without a result.

The dialog names the saved and current networks and explicitly asks whether they
are the same. Only confirmation permits linking the proven certificate to the
old MAC root. This preserves sightings and the baseline. The gateway check uses
the existing per-network cache on confirmation, so a second lookup does not
guarantee a fresh handshake. A changed proof, wrong subnet, missing row, changed
settings, already watched certificate or conflicting canonical root prevents
replacement. A conflicting root can include a certificate already registered by
a foreground scan. Do not merge those histories automatically.

The alias registration and identity-only UPDATE run in one Room transaction.
The watch ID, label, enabled flag and date survive. No schema change. Cancellation
writes nothing. The normal Add action remains separate.

## Checks

Removing the proof recheck made the changed-proof test replace the row incorrectly.
Restored with git checkout before the full gate. Unit tests use a pass-through
transaction fake. No real phone, router switch, Android permission change or
on-device transaction rollback was tested.
