# Save defaults to the checked host

Ping, DNS Lookup, Traceroute and TLS Inspector seed the editable name from the
result draft. Bound the input before HostName.sanitize and DisplayText.flatten.
The host is a standalone field value. A new draft resets it. Recomposition and
state restoration retain edits, including a deliberately cleared field. A pending
retry still uses its original name.

SaveTlsNameTest checks the initial name, edits it, recreates saved state and
checks the name sent to Save. Replacing the default with an empty string failed
the initial-name assertion. Restored with git checkout. No phone use. Keyboard
and rotation behaviour were not checked on hardware.
