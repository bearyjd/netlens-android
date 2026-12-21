# X3 What changed

The Saved tab compares the latest two distinct scan events by capture time.
Saving an older event again cannot move it ahead of a newer capture. If the
two most recent events cannot be compared the card stays hidden. It never
falls back to an older pair. Manual Compare still works independently.

Both captures must have completed, share a canonical strong network key and
range, and contain readable lists matching the stored counts. The summary
uses SavedScanPair without supplying weak-network confirmation. It counts
address changes, new observations and observations missing from the later
scan. Ambiguous observations are counted separately. A count of zero says
nothing about the identity of devices sharing an address.

See all opens the existing comparison dialog for the displayed pair. The
card reads saved snapshots only. It does not update inventory, run a scan,
or require a migration. Gateway, DNS and channel history are unavailable
in the saved snapshots.

SavedScanSummaryTest covers eligibility, chronology, duplicate saves and
uncertainty. SavedScanComparisonRestorationTest exercises See all and
snapshot removal. No physical phone or TalkBack check for this slice.

Removing the canonical key check failed the test for unverified networks
and unreadable scans. Restored with git checkout. The card shares the first
row's lazy list item so finishing a background comparison does not insert
a new item above the visible list.
