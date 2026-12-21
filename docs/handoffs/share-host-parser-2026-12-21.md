# X2 shared host parser

SharedHost.parse in core:network accepts a single host, IP literal or HTTP(S)
URL. It drops paths, queries and fragments, retaining an explicit numeric port
for TLS. Private and loopback addresses are allowed for local tools. Existing
per-tool restrictions still apply. A bare host with a port is ambiguous and
refused. The URL form supports explicit ports.

The parser bounds input before URI and regex work, refuses user info, encoded
authorities, scope IDs, multiple targets and text that flattening would change.
It reuses HostName.sanitize and HostName.canRun and performs no DNS lookup.
This slice registers no intent handler and starts no traffic.

SharedHostTest covers valid hosts, ports, private addresses and IPv6, plus
ambiguous input and malformed authorities. Removing the scheme allowlist
failed the non-web schemes test on ftp://host. Restored with git checkout.
No phone test for this parser-only slice. The chooser follows separately.
