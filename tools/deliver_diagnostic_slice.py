#!/usr/bin/env python3
"""Publish a clean NetLens candidate and optionally merge its reviewed, green head."""

import argparse
import json
import re
import subprocess
import sys
import time
from pathlib import Path

REPO = "bearyjd/netlens-android"
REQUIRED_CHECKS = {"build-and-test", "release-build"}
PR_FIELDS = "url,number,state,headRefOid,baseRefName,mergeStateStatus,mergeCommit,body"
REVIEW_BEGIN = "<!-- netlens-review-evidence:begin -->"
REVIEW_END = "<!-- netlens-review-evidence:end -->"


class Blocked(Exception):
    """A review, repository, or CI gate prevents delivery."""


def command(*args):
    return subprocess.check_output(args, text=True).strip()


def github(*args):
    return json.loads(command("gh", "api", *args))


def view_pr(number):
    return json.loads(command("gh", "pr", "view", str(number), "-R", REPO, "--json", PR_FIELDS))


def require(condition, message):
    if not condition:
        raise Blocked(message)


def verify_review(args):
    review = json.loads(args.review.read_text())
    require(isinstance(review, dict), "Independent review must be a JSON object.")
    require(re.fullmatch(r"[0-9a-f]{40}", args.candidate), "Candidate must be a full commit SHA.")
    require(re.fullmatch(r"[0-9a-f]{40}", args.baseline), "Baseline must be a full commit SHA.")
    require(
        (review.get("verdict"), review.get("baseline"), review.get("candidate"))
        == ("approved", args.baseline, args.candidate),
        "Independent approval does not match the baseline and candidate.",
    )
    require(
        all(isinstance(review.get(key), list) and all(isinstance(item, str) and item.strip() for item in review[key])
            for key in ("checks", "skips")) and review["checks"],
        "Independent evidence must include checks run and any skips.",
    )
    return review


def remote_sha(branch):
    ref = f"refs/heads/{branch}"
    result = command("git", "ls-remote", "origin", ref)
    return result.split()[0] if result else ""


def existing_pr(branch, base, candidate):
    pulls = github(f"repos/{REPO}/pulls", "-X", "GET", "-f", "state=all", "-f", f"base={base}",
                   "-f", f"head={REPO.split('/')[0]}:{branch}")
    for pull in pulls:
        if pull["state"] == "open" or (pull["merged_at"] and pull["head"]["sha"] == candidate):
            return view_pr(pull["number"])
    if any(pull["head"]["sha"] == candidate for pull in pulls):
        raise Blocked("A PR for this candidate was closed without merging.")
    return None


def open_pr(branch, base, args, review):
    head = remote_sha(branch)
    require(not head or head == args.candidate, "Remote branch contains a different candidate.")
    command("git", "push", "origin", f"{args.candidate}:refs/heads/{branch}")
    result = subprocess.run(
        ["gh", "pr", "create", "-R", REPO, "--base", base, "--head", branch,
         "--title", args.title, "--body-file", "-"],
        input=reviewed_body(args.body.read_text(), review),
        text=True,
        check=True,
        stdout=subprocess.PIPE,
    )
    return int(result.stdout.strip().rsplit("/", 1)[-1])


def review_section(review):
    evidence = json.dumps(review, indent=2, sort_keys=True)
    return f"{REVIEW_BEGIN}\n## review_evidence\n\n```json\n{evidence}\n```\n{REVIEW_END}"


def reviewed_body(body, review):
    section = review_section(review)
    pattern = re.escape(REVIEW_BEGIN) + r".*?" + re.escape(REVIEW_END)
    if re.search(pattern, body, flags=re.DOTALL):
        return re.sub(pattern, lambda _: section, body, flags=re.DOTALL)
    return f"{body.rstrip()}\n\n{section}\n"


def publish_review(pr, base, candidate, review):
    require(pr["state"] == "OPEN" and pr["headRefOid"] == candidate and pr["baseRefName"] == base,
            f"{pr['url']} no longer has the reviewed candidate on the expected base.")
    body = reviewed_body(pr["body"], review)
    if body != pr["body"]:
        subprocess.run(
            ["gh", "api", "--method", "PATCH", f"repos/{REPO}/pulls/{pr['number']}", "--input", "-"],
            input=json.dumps({"body": body}),
            text=True,
            check=True,
            stdout=subprocess.DEVNULL,
        )


def wait_for_ci(number, base, args):
    deadline = time.monotonic() + args.wait_minutes * 60
    while True:
        pr = view_pr(number)
        require(pr["state"] == "OPEN" and pr["headRefOid"] == args.candidate and pr["baseRefName"] == base,
                f"{pr['url']} no longer has the reviewed candidate on the expected base.")
        payload = github(f"repos/{REPO}/commits/{args.candidate}/check-runs")
        checks = {
            check["name"]: check["conclusion"] or check["status"]
            for check in payload["check_runs"]
            if check["app"]["slug"] == "github-actions" and check["name"] in REQUIRED_CHECKS
        }
        print(f"CI for {args.candidate}: {json.dumps(checks, sort_keys=True)}", flush=True)
        failed = {name: status for name, status in checks.items() if status not in {"success", "queued", "in_progress", "pending", "requested", "waiting"}}
        require(not failed, f"{pr['url']} remains open. CI did not pass: {failed}.")
        if all(checks.get(name) == "success" for name in REQUIRED_CHECKS):
            if not args.merge or pr["mergeStateStatus"] == "CLEAN":
                return pr
        require(time.monotonic() < deadline, f"{pr['url']} remains open. Pending CI or merge gate ({pr['mergeStateStatus']}).")
        time.sleep(20)


def verify_integration(pr, base, candidate):
    integrated = pr["mergeCommit"]["oid"]
    command("git", "fetch", "origin", base)
    command("git", "merge-base", "--is-ancestor", integrated, "FETCH_HEAD")
    command("git", "merge-base", "--is-ancestor", candidate, integrated)
    command("git", "diff", "--exit-code", candidate, integrated)
    print(f"Integrated {integrated} is on origin/{base}, with the reviewed candidate tree.")


def deliver(args):
    review = verify_review(args)
    require(not command("git", "status", "--porcelain"), "Candidate worktree must be clean.")
    require(command("git", "rev-parse", "HEAD") == args.candidate, "Worktree HEAD differs from the reviewed candidate.")
    require(args.baseline != args.candidate, "The proposed candidate has no commits beyond the baseline.")
    command("git", "merge-base", "--is-ancestor", args.baseline, args.candidate)
    origin = command("git", "remote", "get-url", "origin").lower().removesuffix(".git")
    require(origin in {f"https://github.com/{REPO}", f"git@github.com:{REPO}", f"ssh://git@github.com/{REPO}"},
            "Origin must point to the NetLens GitHub repository.")
    base = json.loads(command("gh", "repo", "view", REPO, "--json", "defaultBranchRef"))["defaultBranchRef"]["name"]
    branch = command("git", "branch", "--show-current")
    require(branch and branch != base, "An isolated feature branch is required.")
    pr = existing_pr(branch, base, args.candidate)
    if pr:
        print(f"PR {pr['url']}", flush=True)
        if pr["state"] == "MERGED":
            verify_integration(pr, base, args.candidate)
            return
    require(remote_sha(base) == args.baseline, "Remote default moved. Review a candidate against the new baseline.")
    if pr is None:
        pr = view_pr(open_pr(branch, base, args, review))
        print(f"PR {pr['url']}", flush=True)
    publish_review(pr, base, args.candidate, review)
    number = pr["number"]
    pr = wait_for_ci(number, base, args)
    require(review_section(review) in pr["body"], f"{pr['url']} no longer displays the independent approval.")
    if not args.merge:
        print(f"{pr['url']} is green and open for merge authorization.")
        return
    require(remote_sha(base) == args.baseline, f"{pr['url']} remains open. Default moved during CI.")
    print(command("gh", "pr", "merge", str(number), "-R", REPO,
                  "--merge", "--match-head-commit", args.candidate), flush=True)
    merged = view_pr(number)
    require(merged["state"] == "MERGED" and merged["mergeCommit"], f"{pr['url']} remains open. GitHub did not merge it.")
    verify_integration(merged, base, args.candidate)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--baseline", required=True)
    parser.add_argument("--candidate", required=True)
    parser.add_argument("--title", required=True)
    parser.add_argument("--body", required=True, type=Path)
    parser.add_argument("--review", required=True, type=Path)
    parser.add_argument("--merge", action="store_true", help="Use only with explicit merge authorization.")
    parser.add_argument("--wait-minutes", type=int, default=30)
    args = parser.parse_args()
    if args.wait_minutes < 0:
        parser.error("--wait-minutes must be nonnegative")
    try:
        deliver(args)
    except (Blocked, OSError, ValueError, subprocess.CalledProcessError) as error:
        print(f"Delivery blocked: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
