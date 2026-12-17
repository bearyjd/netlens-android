---
id: 0091
question: Should NetLens label inferred timeouts, unsampled gaps and recovery in the Ping view?
status: approved
decided_on: 2026-12-16
decided_by: human
chosen: Ship feature 0091. The user chose on 2026-12-16 to ship it despite thin evidence, superseding the 2026-12-11 postponement.
alternatives:
  - option: Adopt 0091 as proposed
    why_not: The cited research (f1, f2) shows competitor timelines and scrubbing, not gap or recovery labelling. f1 could not be read and f4 is a coverage-map thread.
  - option: Reject 0091
    why_not: The idea is small, grounded in the existing Ping chart, and newer Reddit threads ask for outage history. Rejecting would stop it being proposed again.
rationale: The user decided to ship despite thin, partly unchecked evidence; the open items below remain unresolved and are kept for the record.
evidence: [research:0091#f1, research:0091#f2]
features: [feature:netlens/0091]
---

Update 2026-12-16: the user decided to ship this feature despite the thin evidence listed under
"Open before revisiting". The 2026-12-11 postponement above is superseded; the open items remain
unresolved and are kept for the record.

History: the original 2026-12-11 choice was "Postpone feature 0091 until its research is reviewed and the user-need evidence is stronger." with rationale "Evidence is thin and partly unchecked. Revisit after the open items below."

App backgrounding or Doze stalls are not modeled as an 'unsampled gap'; only a user pause is, and a stalled process shows as an inferred timeout once later sequence numbers arrive.

Open before revisiting:

- Read the Fing Timeline of Events page (f1); the fetch returned 403.
- f4 (WiFiman Wizard export thread) is about a coverage map, not latency; its `firsthand` tag should be `author`.
- Four newer Reddit threads (2026-02-20 to 2026-11-07) were found by Codex and not independently checked. Threads asking for an outage log with a report are the closest demand signal.
- Define a real milestone; `milestone:netlens/m3` does not exist in this repository.
