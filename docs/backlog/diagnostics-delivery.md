# Repeatable diagnostics delivery

Start **Deliver repeatable diagnostics** in the Paseo Playbooks plugin. Select a single
roadmap improvement and the delivery mode. The scope gate records the live default SHA,
acceptance criteria and delivery approval. The default mode opens a PR. Choose
`merge_if_green` to authorize merging after independent review and CI.

The implementation step commits named paths in its isolated feature worktree. A separate
read-only role reviews the full SHA and sends confirmed findings back to implementation.
The next review starts on the new clean SHA. The loop allows two correction rounds.
The delivery step turns the independent result into the PR's `review_evidence` and uses
`tools/deliver_diagnostic_slice.py` to enforce the exact head and CI gates.

The helper needs Python 3.9 or newer, Git, and an authenticated GitHub CLI with access to
NetLens. It can also be invoked from the feature worktree with an independently reviewed
candidate, its baseline, a review JSON file, and the PR title and Markdown body. Use
`--help` for arguments. Without `--merge`, it leaves the green PR open.
CI failure, a moved default branch, or a conflicting head leaves the PR open and
the run reports the blocking check. A retried delivery reuses the open PR for the branch.
