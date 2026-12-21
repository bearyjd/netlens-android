# X3 Diagnosis summary with history

Preview summary with tool history reads the most recent saved Ping, DNS, TLS
and Traceroute results through core data DAOs once per request. Opening
Diagnosis does not query history or start a probe. No feature imports,
schema changes or new traffic. The existing text report and CSV stay separate.

The preparation time is the time of the preview request. Each saved result
has its own timestamp. The summary warns that saved results may be from a
different network or destination. Only the existing Diagnosis verdict
provides the findings. The history block is supplemental.

Ping shows replies, packets sent and average round trip when available.
DNS counts saved answers. TLS reports only the stored certificate
check result. Older rows checked expiry alone. Traceroute shows hop numbers.
Missing results are omitted,
and unreadable data is labelled unavailable. No names, certificates, DNS
answer text or address strings enter the saved-results model. IPs remain
excluded under docs/PRIVACY_POLICY.md. No IP disclosure switch was added.

Copy and Pro sharing use the exact frozen preview. Tests cover history
projection, malformed values, no replies, explicit loading, stable preview
and the share gate. No physical phone, TalkBack or recipient-app check.

Accepting hop zero caused the malformed-hop test to fail on a saved list
containing zero and two. Restored the range check with git checkout.
