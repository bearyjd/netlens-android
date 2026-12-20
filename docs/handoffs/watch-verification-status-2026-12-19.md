# Watch verification status (2026-12-19)

An enabled gateway-ID watch on the current subnet makes a failed match ambiguous.
A changed router certificate, an unavailable proof and a different router on the
same private range can look alike. Devices now says “Couldn’t verify this network”
with the attempt time. It keeps the last successful check visible.

WatchRunner uses the existing candidate predicate for the reason only. A valid
match still wins across all enabled rows. A missing proof or unmatched identity
ends the run before discovery, inventory writes or alerts. The worker completes
without retry. No extra handshake, alias, weak identity fallback or change to VPN
guards. With no candidate, the existing away status remains. Legacy MAC-only
watches with unreadable ARP remain a separate owner decision.

Preferences store enum names. COULD_NOT_VERIFY is additive. The four existing
names retain their meanings and unknown names still read as no result. No Room
change is needed.

## Device coverage

No phone access for this slice. The status text, recovery after a router
certificate change and the last-checked time have not been verified on a phone.

## Local verification

All three unit-test tasks and both debug assemblies passed. WatchRunnerTest
covers the four old preference names, missing proof, mismatched certificates,
and a later matching row. Temporarily returning NotWatched on a row mismatch
failed “a different certificate on the same subnet records failed verification
and keeps the last check” with expected CouldNotVerify, actual NotWatched.
Restored the staged source before the full gate. The diff and control-character
checks passed.
