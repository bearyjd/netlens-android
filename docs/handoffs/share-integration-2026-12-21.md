# X2 Send to NetLens

The exported ShareActivity accepts ACTION_SEND text/plain with one text extra.
It ignores sender routing and run flags, rejects streams and multiple items,
and replaces the activity intent before Navigation can read deep-link extras.
Invalid input opens an empty form. The original URL never goes into routes,
saved form state or history. Android controls the sending app's own intent.

Run is the only action that queues a diagnostic. The app checks the editable
host against HostName, ToolQuery and the destination predicates. Ping sends
four packets, DNS requests A and AAAA, TLS shows the explicit URL port or 443,
and Traceroute uses the existing settings. Changing hosts drops the custom
port. WHOIS sends domains to the registry. IPs use reverse DNS, which is the
only option for IPv6 literals. Unsupported tools are omitted.

Requests live in memory, belong to one navigation entry and host, and are
consumed once. An ordinary WHOIS link still fills the field without running.
The app depends on each tool independently. No feature dependencies, new
permissions or schema changes.

ShareActivityTest checks manifest resolution and discarding sender extras.
ShareChooserTest covers rejected shares, editing, rotation and confirmation.
ShareRunTest covers destinations, options and consumption. WhoisViewModelTest
covers reverse DNS for IPv6. Temporarily starting a run on composition made
receiptSelectionEditingAndRestorationNeverRun fail with two runs instead of
zero. Restored with git checkout and reran successfully.

No physical phone test yet. The manual check is to share a synthetic web URL,
verify only the host and TLS port appear and no diagnostic starts, then
confirm one loopback Ping and check history.
