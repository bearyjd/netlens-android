# Paste a host

The shared chip reads the single clipboard item's text on tap, including when
there are no other suggestions. It never coerces URIs, saves clipboard data or
starts traffic. While running, the existing enabled gate covers Paste too.
The input is bounded before regex work. DisplayText.flatten must leave the
trimmed text unchanged. HostName.sanitize, literal IPv6 syntax checking and the
destination tool's validator must all accept it. A URL, host with a port, scope,
invisible controls or multiple lines is refused. TLS keeps the existing port.

ClipboardHostTest covers plain names, IPs and rejected text. Removing IPv6 syntax
validation made the hostile-input test accept abc:443. The source was restored
with git checkout. A TLS Compose test pastes with no suggestions, without
inspecting or changing ports. No phone or Android clipboard privacy UI tested.
