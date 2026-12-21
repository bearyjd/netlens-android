# X4 Wi-Fi exports and device aliases

Devices already has a Custom name field in DeviceDetailSheet. It saves
through the existing user-details path. No second alias editor, inventory
writes or schema changes were needed.

The Networks tab keeps its text actions and adds a CSV preview of all bands
from the last displayed scan. Each reading gets its own row even when names
repeat. Capture time is epoch milliseconds or blank when unavailable.
The earlier_results field uses the same freshness rule as the screen.

On the Survey tab, compare two saved surveys and choose Preview export.
Text and CSV use the existing comparison. Both preserve earlier-to-later
order, skipped counts and the distinction between same, different and
unknown serving access points. A CSV with no matches has one metadata
row with empty measurement fields. The comparison does not export the
associated SSID. Names can still reveal locations, so the preview states
which names are included. Neither new export includes hardware addresses
or coordinates. No new collection or permissions.

Copy works without Pro. Sharing uses the existing Pro entitlement.
A CSV file is written only on Share, in a dedicated private cache directory,
with a unique name and a read grant for the chosen recipient. Preview state
is in memory, so reopening after recreation requires a new preview. Text
uses the system text share sheet. The shared CSV cell formatter in core
flattens untrusted text, escapes quotes and neutralizes formula prefixes.
Only typed numbers bypass the text formatter for signed measurements.

Tests cover hostile and duplicate names, unknown capture times, comparison
direction, unmatched counts, preview switching, clipboard contents, Pro
gating, URI permissions and reading an earlier share after a new share.
No physical phone, TalkBack, spreadsheet or external recipient test.

Temporarily bypassing csvCell for network names made the hostile-cell test
find three lines instead of two. Restored with git checkout. Both file
shares in the provider test use one Robolectric cache directory because
FileProvider caches its resolved root by authority.
