Read AGENTS.md and CLAUDE.md. Publish only the approved scope and exact candidate from this run.
Persist the original independent review in the PR under `review_evidence`. Write supporting files
outside the worktree. The helper takes the baseline, candidate, title, PR body, and a review JSON
with `verdict`, `candidate`, `baseline`, `checks` and `skips`. Transcribe these fields from the
independent review evidence, and fail if any required field is absent or ambiguous.

Use `python3 tools/deliver_diagnostic_slice.py` to publish and check the reviewed candidate.
Pass `--merge` only for the approved `merge_if_green` delivery mode. If the implementation is
already open, reuse that PR. Do not bypass branch protection, rerun unrelated jobs, or merge
outside the helper. Report the helper's result and any outstanding device acceptance checks.
