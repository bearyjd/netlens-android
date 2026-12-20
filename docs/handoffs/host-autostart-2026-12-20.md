# Explicit runs and handoffs

Open still fills the form. Open and run re-reads the saved item and validates
the target and options at the destination. Continuous ping has no automatic run.
Fixed saved pings take 4, 8 or 16 packets. Ping handoffs and History use four.
History reruns the recorded TLS port and DNS types that answered. Other History
tools keep their existing navigation.

RunRequests is in memory and consumed once by the destination back-stack entry
and exact host. A URI or restored screen alone cannot supply a request. Ping and
Traceroute accept internal handoffs except from traceroute hops. DNS and TLS
handoffs only run from History. Invalid or changed input does not start work.
No new permission, endpoint or saved-state flag.

The route tests cover host and entry binding, single consumption and tool scope.
Removing the entry comparison made the exact-entry test fail. Restored with
git checkout. Feature tests cover bounded fixed Ping, trace, DNS options and TLS
refusals. No phone use. Rotation, real navigation and traffic timing were not
tested on Android hardware.
