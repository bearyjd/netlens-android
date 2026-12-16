# Later candidates: outage context, progressive traceroute, DNS response details

Status: richer DNS response details and progressive traceroute (as repeated per-hop statistics, #313) are implemented; outage context was dropped by the maintainer on December 16, 2026 and is kept below only as the record of why. Written
December 14, 2026 against master at `b3e687b2`. Claims about NetLens come from reading that code,
and the DNS section's "Before" describes it. Anything marked **unverified** was
not run or not found in a primary source.

## Recommendation

**Richer DNS response details** was recommended first and is now implemented. It shows data NetLens
already receives, and needs no provider decision, new dependency, permission or destination.

| Candidate | Provider decision | State |
| --- | --- | --- |
| Richer DNS response details | None | Implemented |
| Progressive traceroute | None; hop geolocation stays with `ipwho.is` | Fix the parser problem below first |
| Outage context | **Required** | Dropped on December 16, 2026; no provider checked here fits as is |

## Traceroute parser problem (affects the shipped tool)

`TracerImpl` runs `ping -c 1 -t <ttl> -W 2` without `-n` and takes the first token after `from` as
the hop address. [Android's ping source](https://android.googlesource.com/platform/external/iputils/+/refs/heads/android16-release/ping.c)
prints `From 192.0.2.1: icmp_seq=1 ...` and, when the address has a reverse DNS name,
`From name (192.0.2.1): ...`. Echo replies end the address with a colon too. So the captured
"address" is either the address with a trailing colon or the reverse name. Applying the two regexes
to sample lines shows both, and `PingOutputParserTest` already asserts the colon for Ping.

Inferred consequences, **unverified on a phone**:

- The destination never equals the resolved target address, so a trace that reaches it keeps
  probing to hop 30.
- Hops captured with a colon are expected to fail the public-address check, so they get no location.
- A hop with a reverse name shows the name instead of the address. `HopGeolocator` resolves it and
  puts the name, which the router's operator controls, into the `ipwho.is` URL. The comment there
  says only a validated public IP appears in the path.

Reproduce on a phone and fix this on its own: pass `-n`, parse an address literal without the
colon, and test with captured Android lines.

## Progressive traceroute

**Today.** Hops already appear one at a time as the `Tracer` flow emits them. Each TTL gets one
probe in its own `ping` process, up to 30. A TTL-exceeded line has no `time=`, so intermediate hops
have no round-trip time, and `LatencyBar` and the latency-spike badge have data only for replies
from the destination. The target is checked for a probe-answering VPN before and after the run.
That check (`ProbeInterceptionDetector.isIntercepted`) tests TCP handshakes only.
Public hop addresses go to `ipwho.is`, and History stores hop number, address and one time as JSON.

**Change.** "Progressive" should therefore mean repeated statistics, not streaming. Hurricane
Electric describes its [Progressive Traceroute](https://networktools.he.net/) only as detailed
statistics for a route. Proposed: after discovery, a bounded number of user-started rounds with
sent, received, loss and min/average/max per hop. Options for hop timing:

| Option | Tradeoff |
| --- | --- |
| Ping each discovered hop address directly | No native code. It times an echo to the router, which some routers ignore; label it that way. Recommended. |
| Time the `ping` process for TTL probes | Includes process start-up, so the number is not a network round trip. |
| Native socket that reads the ICMP error queue | Times the real TTL probe, but adds NDK code and per-ABI testing. Android support for it is **unverified**. |

**Privacy and provider.** No new third party. Look up each unique address once per trace, not once
per round. Probe traffic to routers on the path grows with the round count. The current
public-address check does not exclude carrier-grade NAT space (`100.64.0.0/10`), so those addresses
are sent to `ipwho.is`; tighten it while there. Its
[documentation](https://ipwhois.io/documentation) gives a free limit of 1,000 requests per day per
client address and allows commercial use.

**Risks.** Routers commonly rate-limit ICMP, so loss at one hop with none further on is not path
loss, and the screen must say so. Routes can change between rounds; show more than one address per
TTL instead of merging them. A VPN can come up mid-run, so check around every round with both
`isIntercepted` and Ping's ICMP documentation-address check (`fakesPingReplies` in `PingViewModel`):
the first judges TCP only, and hop statistics are ICMP. The shipped Traceroute lacks the ICMP check.
`TracerImpl` passes the hostname to plain `ping` without `-4`, so a dual-stack name may be traced
over IPv6, where the hop-limit message may not match the parser (**unverified**). Decide whether to
force IPv4 or parse both. Stop when the screen is left.

**Tests.** Make the parser and the statistics pure functions with fixtures, and inject the process
runner (today `TracerImplTest` covers only host validation). Cover reverse names, colons, timeouts,
address changes, early arrival, cancellation and a VPN appearing between rounds. Then compare with a
desktop traceroute on Wi-Fi, mobile data and a VPN on real phones.

## Richer DNS response details

**Implemented** in `feature:dns` after this was written. A timeout or socket error for one record
type is an explicit transport-error result for that type and does not discard the other types.
The flags shown are `aa`, `tc`, `rd` and `ra`; `ad` and `cd` are left out with DNSSEC. Each section
shows at most 100 records. Not yet tried on a phone.

**Before.** `DnsResolverImpl` sends one query per selected type with dnsjava 3.6.2 to `8.8.8.8` or
the user's resolver setting. From the response it keeps the answer records of the requested type:
name, value and TTL. It discards:

- the response code, so a name that does not exist (NXDOMAIN) and a name with no record of that
  type both show as an empty result
- CNAME records in an A or AAAA answer, so the alias chain is invisible
- header flags, the authority and additional sections, the server asked and the response time

**Change.** Return one result per query: response code, flags, server, elapsed time, all
answer records under their own type, and the authority section (the SOA explains a negative
answer). Show a short summary per type with details collapsed, and add the same to Copy and Share.
A query with no reply returns a transport error instead. This changes the `DnsResolver` interface, its fake, the ViewModel and the screen, inside
`feature:dns`. Keep History's stored strings as they are, so no Room migration.

Leave out of the first version:

- **DNSSEC.** Setting the AD bit can show that the resolver *reports* validated data
  ([RFC 6840, 5.7](https://www.rfc-editor.org/rfc/rfc6840#section-5.7)). NetLens would not be
  validating, and the label must not imply it.
- **Extended DNS errors.** dnsjava has the option class; whether the default resolver sends it is
  **unverified**.
- **UDP or TCP.** dnsjava retries truncated UDP answers over TCP
  ([`SimpleResolver`](https://github.com/dnsjava/dnsjava/blob/v3.6.2/src/main/java/org/xbill/DNS/SimpleResolver.java));
  how to report which one answered is **unverified**.
- **System resolver comparison.** The lookup addresses a server directly, so it says nothing about
  Android's configured resolver or Private DNS. Comparing through
  [`android.net.DnsResolver`](https://developer.android.com/reference/android/net/DnsResolver) is a
  separate feature.

**Privacy and provider.** Same queries to the same server. No policy or F-Droid change.

**Risks.** Responses are hostile input. dnsjava
[escapes non-printable bytes](https://github.com/dnsjava/dnsjava/blob/v3.6.2/src/main/java/org/xbill/DNS/Record.java)
in text values; still pass displayed and exported strings through `DisplayText.flatten`, and cap how
many records are shown. Lazy-list keys for new sections need their own namespace. A failed type
failed the whole lookup; per-type response codes and per-type transport errors replace that, since a
timeout or socket error has no response code.

**Tests.** Build dnsjava `Message` objects in the test and feed a pure mapper: NXDOMAIN, no data,
CNAME chain, SERVFAIL for one type, a transport error for one type, truncation flag, hostile TXT. Extend the ViewModel and render
tests. Do not add live queries; `DnsResolverImplTest` already makes some, which depend on the
network.

## Outage context

**Today.** No code. Connection Diagnosis reports the state of this phone's network only.

**Change.** A user-started lookup that shows reported outages for a country or network the user
picks, with source and time. It belongs in its own module; features must not depend on each other.
It can add evidence, but no report does not mean there is no outage.

**Provider options.**

| Source | What was found |
| --- | --- |
| Cloudflare Radar [outage annotations](https://developers.cloudflare.com/api/resources/radar/subresources/annotations) | A request without a token is rejected. API data is [CC BY-NC 4.0](https://developers.cloudflare.com/radar/). A token cannot ship in an open-source app, and the non-commercial term may conflict with the paid Play version (legal question, not answered here). |
| [IODA](https://ioda.inetintel.cc.gatech.edu/) (Georgia Tech) | No published API or reuse terms found. The API did not respond from this machine on December 14. Coverage and terms are **unverified**. |
| Individual services' status pages | A different feature: it answers "is this service down", not "is my region down", and needs a list of services to maintain. |
| Commercial crowdsourced outage services | Not evaluated. |

**Decision (December 16, 2026): dropped by the maintainer.** The options were to drop it, or ask IODA or Cloudflare in writing whether a
free and paid AGPL app may query them, and under which credential. A user-supplied Radar token,
like the AbuseIPDB key, avoids shipping a secret but not the licence question. A NetLens proxy
would break the privacy policy's statement that no request goes through the developer.

**Privacy.** The provider sees the phone's IP address and the country or network asked about. Let
the user pick it; deriving it from their IP address is a second disclosure needing its own consent.
Update the privacy policy, store text and F-Droid `NonFreeNet` list before shipping.

**Risks.** The lookup fails when the connection is fully down, which is when it is wanted. Coarse
reports can be read as a verdict on the user's own line. Terms and availability can change.

**Tests.** A hand-written fake and Ktor `MockEngine`: empty, stale, malformed, oversized, rate
limited and offline responses, redirect SSRF with `SsrfRedirectProbe`, and no request before the
user asks.
