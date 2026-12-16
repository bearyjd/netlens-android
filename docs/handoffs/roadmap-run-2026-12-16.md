# Roadmap run, December 16, 2026

Master includes everything below. **v1.8.0 is still not tagged and not published.** Nothing was
signed, released or submitted to another project. No change below has run on a phone.

## Merged

| PR | Change | Review |
| --- | --- | --- |
| #312 | Connection Diagnosis and its optional `www.google.com:443` check named in the store description and the F-Droid `NonFreeNet` text (drafted, not submitted) | Two reviewers |
| #315 | Store wording now says the report leaves out Wi-Fi names and IP addresses, matching the in-app text | Diff read against `strings.xml`; no separate reviewer |
| #311 | Endpoint Monitor detail bar sits below the status bar; system Back returns to the list | Two reviewers |
| #313 | **Measure hops** in Traceroute: per-hop sent, received, loss, min/avg/max over up to 10 user-started rounds | Two reviewers, then a re-review of the fixes |
| #308 | SSDP discovery limited to the scanned IPv4 range, at most 128 responders per pass | **Merged before any independent review** |
| #314 | Follow-up to #308: tests for subnet-before-cap and no-redirect, pipeline-filter test, ASCII-only digits in `isInSubnet`, changelog entry | One reviewer |

## Findings worth keeping

- #313: opening a saved target during a measuring round left the round running and wrote a round
  count into the new screen. Fixed before merge, with a regression test. Hops at loopback, unspecified
  and multicast addresses are no longer pinged.
- #308: removing the subnet check before the cap, or enabling redirects on the description fetch,
  passed every test. #314 pins both.
- SSDP: the cap is first-come, so forged in-subnet replies can still fill it before real devices
  answer. It bounds cost, not starvation. IPv6 responders no longer appear.

## Not done

- **#286, ping gaps:** [decision 0091](../etat-major/decisions/0091-ping-gap-recovery-evidence.md)
  postponed it, but you then decided to ship it; the record is now adopted and the branch has master merged in; merged on the user's decision after review; see PR #286.
- **Outage context:** dropped by the maintainer on December 16, 2026 (no suitable provider; see the feasibility spec).
- **Phone checks:** #311 (Pixel Fold layout), #313 (ping output on a real device, measuring rounds),
  plus the unchanged list in the [December 14 handoff](overnight-2026-12-14.md).
- **Release:** choosing the commit, signing, tag, F-Droid submission, the iperf license audit, the
  local-network permission matrix and the 16 KB load check.
- Nits left: `Column` in the #311 detail screen is not re-indented; the F-Droid `NonFreeNet` text
  omits the WHOIS lookups the merge request lists; roadmap item 3 still says "SSIDs and local
  addresses omitted by default".

## Process note

The `reviewed-pr` workflow script assumes an npm project (`npm run typecheck`, `npm test`) and a new
PR, so on this repo every run stopped at its first step. Reviews and merges were run by hand with
independent reviewers and a check that CI was green on the exact head commit before each merge.
