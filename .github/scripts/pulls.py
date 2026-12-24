"""What GitHub knows about the pull requests, for helper-bot.py and merge-plan.py."""
import json
import os
import subprocess
import time

NEWCOMERS = {"FIRST_TIMER", "FIRST_TIME_CONTRIBUTOR", "NONE"}
FINE = {"SUCCESS", "SKIPPED", "NEUTRAL"}

FIELDS = """number title isDraft mergeable reviewDecision authorAssociation mergedAt body headRefOid
  author { login __typename }
  labels(first: 20) { nodes { name } }
  files(first: 100) { nodes { path } }
  comments(last: 100) { nodes { databaseId body createdAt author { login __typename } } }
  reviews(last: 50) { nodes { state submittedAt } }
  commits(last: 1) { nodes { commit { committedDate statusCheckRollup { contexts(first: 100) { nodes {
    ... on CheckRun { name status conclusion detailsUrl checkSuite { workflowRun { workflow { name } } } } } } } } } }"""
QUERY = """query($owner: String!, $name: String!) { repository(owner: $owner, name: $name) {
  open: pullRequests(states: OPEN, last: 50) { nodes { %s } }
  merged: pullRequests(states: MERGED, first: 20, orderBy: {field: UPDATED_AT, direction: DESC}) { nodes { %s } }
} }""" % (FIELDS, FIELDS)


def gh(*args, token=None):
    env = {**os.environ, "GH_TOKEN": token} if token else None
    # now and then the answer of github is empty. asking again is fine, writing a comment again is not
    asks = args[0] == "graphql" or not {"-X", "-f"} & set(args)
    for wait in (3, 10, 0) if asks else (0,):
        done = subprocess.run(["gh", "api", *args], stdout=subprocess.PIPE, encoding="utf-8", env=env)
        try:
            if done.returncode == 0:
                return json.loads(done.stdout) if done.stdout or asks else None
        except ValueError:
            pass
        time.sleep(wait)
    raise subprocess.CalledProcessError(done.returncode, done.args)


def pull_requests(repo):
    owner, name = repo.split("/")
    # github finds out about conflicts only when somebody asks, and needs a moment for it
    for wait in (5, 10, 20, 0):
        found = gh("graphql", "-f", f"query={QUERY}", "-f", f"owner={owner}", "-f", f"name={name}")["data"]["repository"]
        if not wait or all(pr["mergeable"] != "UNKNOWN" for pr in found["open"]["nodes"]):
            break
        time.sleep(wait)
    return found["open"]["nodes"], found["merged"]["nodes"]


def checks(pr):
    rollup = pr["commits"]["nodes"][0]["commit"]["statusCheckRollup"]
    return [c for c in rollup["contexts"]["nodes"] if c.get("name")] if rollup else []


def of_ci(check):
    return ((check["checkSuite"] or {}).get("workflowRun") or {}).get("workflow", {}).get("name") == "CI"


def waits_for_author(pr):
    reviews = pr["reviews"]["nodes"]
    asked = max((r["submittedAt"] for r in reviews if r["state"] == "CHANGES_REQUESTED"), default="")
    answers = [c["createdAt"] for c in pr["comments"]["nodes"] if c["author"] == pr["author"]]
    answers.append(pr["commits"]["nodes"][0]["commit"]["committedDate"])
    return pr["reviewDecision"] == "CHANGES_REQUESTED" and asked > max(answers)


def state(pr, refused):
    """refused has the commits whose checks only failed because of a download, see restart.py"""
    ci = [c for c in checks(pr) if of_ci(c)]
    if pr["mergedAt"]:
        return "merged"
    if pr["mergeable"] == "UNKNOWN":
        return None
    if pr["mergeable"] == "CONFLICTING":
        return "conflict"
    if not ci:
        return "start" if pr["authorAssociation"] in NEWCOMERS else "running"
    if any(c["status"] != "COMPLETED" for c in ci):
        return "running"
    if failed(pr):
        only_ci = all(of_ci(c) for c in failed(pr))
        # with a wrong address in there, the download of maven fails too
        wrapper = any(f["path"].startswith((".mvn/", "mvnw")) for f in pr["files"]["nodes"])
        return refused.get(pr["headRefOid"], "failed") if only_ci and not wrapper else "failed"
    if waits_for_author(pr):
        return "review"
    if pr["isDraft"]:
        return "draft"
    return "approved" if pr["reviewDecision"] == "APPROVED" else "green"


def failed(pr):
    broken = [c for c in checks(pr) if c["status"] == "COMPLETED" and c["conclusion"] not in FINE]
    # this one only sums up the others
    return [c for c in broken if c["name"] != "CI passed"] or broken
