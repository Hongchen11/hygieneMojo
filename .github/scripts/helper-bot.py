#!/usr/bin/env python3
"""Keeps one comment on each pull request of a contributor. It says what happens next, and whose turn it is.

  helper-bot.py              writes and updates the comments
  helper-bot.py --dry-run    only prints them

Needs GH_REPO, and gh with a token. The comments are written with BOT_TOKEN when it is set.
"""
import json
import os
import re
import subprocess
import sys
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path

MAINTAINERS = {"OWNER", "MEMBER", "COLLABORATOR"}
NEWCOMERS = {"FIRST_TIMER", "FIRST_TIME_CONTRIBUTOR", "NONE"}
MARKER = re.compile(r"<!-- helper-bot ([a-z]+) ([a-z]+) -->")
# github tells nobody about these, so they get a new comment. all others only change the old one
LOUD = {"conflict", "failed", "merged"}
FINE = {"SUCCESS", "SKIPPED", "NEUTRAL"}
MAX_ISSUES = 3

FIELDS = """number title isDraft mergeable reviewDecision authorAssociation mergedAt body
  author { login __typename }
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
    done = subprocess.run(["gh", "api", *args], check=True, stdout=subprocess.PIPE, encoding="utf-8", env=env)
    return json.loads(done.stdout) if done.stdout else None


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


def state(pr):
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
        return "failed"
    if waits_for_author(pr):
        return "review"
    if pr["isDraft"]:
        return "draft"
    return "approved" if pr["reviewDecision"] == "APPROVED" else "green"


def failed(pr):
    broken = [c for c in checks(pr) if c["status"] == "COMPLETED" and c["conclusion"] not in FINE]
    # this one only sums up the others
    return [c for c in broken if c["name"] != "CI passed"] or broken


def local_commands():
    rows = re.findall(r"^\| ([^|]+) \|[^|]+\| ([^|]*)\|$", Path("CONTRIBUTING.md").read_text(encoding="utf-8"), re.MULTILINE)
    return {name: command.strip() for name, command in rows if "`" in command}


def failed_list(pr):
    commands = local_commands()
    lines = []
    for check in sorted(failed(pr), key=lambda c: c["name"]):
        command = next((c for name, c in commands.items() if check["name"].startswith(name)), "")
        # the pull request can rename its checks, so nothing in there may become a link or call somebody
        name = re.sub(r"[^\w .,()/-]", "", check["name"])[:80]
        lines.append(f"- [{name}]({check['detailsUrl']})" + (f", on your machine: {command}" if command else ""))
    return "\n".join(lines)


def conflict(pr, repo):
    text = f"""**Your turn:** this pull request has a conflict with `main`. GitHub doesn't start the checks until it is solved.

```bash
git fetch https://github.com/{repo}.git main
git merge FETCH_HEAD
# fix the files that git names, then
git add -A
git commit --no-edit
git push
```"""
    if any(f["path"] == "CHANGELOG.md" for f in pr["files"]["nodes"]):
        text += f"""

You changed CHANGELOG.md, so the conflict is probably there. Run `git checkout --theirs CHANGELOG.md` after the merge and put your entry into a [file of its own](https://github.com/{repo}/blob/HEAD/changelog.d/README.md)."""
    return text


def next_issues(login, repo):
    def issues(query):
        return [i for i in gh(f"repos/{repo}/issues?state=open&per_page=100&{query}") if "pull_request" not in i]

    # the bot for "take" allows no more than that
    if len(issues(f"assignee={login}")) >= MAX_ISSUES:
        return ""
    free = [i for label in ("good first issue", "help wanted") for i in issues(f"assignee=none&labels={label.replace(' ', '%20')}")
            if all(l["name"] != "needs decision" for l in i["labels"])]
    # a normal link would leave a "mentioned this" on each of these issues
    lines = list(dict.fromkeys(f"- [#{i['number']}](https://redirect.github.com/{repo}/issues/{i['number']}) {i['title']}"
                               for i in free))[:MAX_ISSUES]
    return "\n\nIf you want to do another one, these are free:\n\n" + "\n".join(lines) if lines else ""


def merged(pr, repo):
    login = pr["author"]["login"]
    count = gh("graphql", "-f", "query=query($q: String!) { search(type: ISSUE, query: $q) { issueCount } }",
               "-f", f"q=repo:{repo} is:pr is:merged author:{login}")["data"]["search"]["issueCount"]
    text = "Merged, thank you!"
    if count > 1:
        text += f" You have {count} merged pull requests here now."
    else:
        text += " This is your first merged pull request here, congratulations!"
    return text + next_issues(login, repo)


def message(pr, now, repo):
    files = f"https://github.com/{repo}/blob/HEAD"
    login = pr["author"]["login"]
    if now == "merged":
        return f"@{login} " + merged(pr, repo)

    text = f"Hi @{login}, I'm console-mojoAdmin, the helper bot of this project."
    if pr["authorAssociation"] in NEWCOMERS:
        text += " Welcome, and thank you for the pull request!"
        body = pr["body"] or ""
        if "## What and why" not in body or "## Testing" not in body:
            text += (f" One small thing: please use the headings of [our template]({files}/.github/PULL_REQUEST_TEMPLATE.md)"
                     " in the description. It makes the review faster.")
    text += "\n\n" + {
        "conflict": lambda: conflict(pr, repo),
        "start": lambda: "**Our turn:** the checks haven't started yet. For new contributors a maintainer has to start them,"
                         " so this can take a while. There is nothing to do for you.",
        "running": lambda: "The checks are running, this takes a few minutes.",
        "failed": lambda: f"**Your turn:** not all checks passed.\n\n{failed_list(pr)}\n\n"
                          f"[CONTRIBUTING.md]({files}/CONTRIBUTING.md#checks-on-a-pull-request) explains each check."
                          " If a failure has nothing to do with your change, just say so here.",
        "review": lambda: "**Your turn:** the review asks for changes. Push them to the same branch,"
                          " and ask here if something is unclear.",
        "draft": lambda: "All checks passed. This is still a draft, so press **Ready for review** when you want one.",
        "green": lambda: "**Our turn:** all checks passed. A maintainer reviews this next, there is nothing to do for you until then.",
        "approved": lambda: "**Our turn:** this is approved and all checks passed. A maintainer merges it next.",
    }[now]()
    return text + "\n\n<sub>I update this comment when something changes. A person reviews the code.</sub>"


def update(pr, repo, token, dry_run):
    now = state(pr)
    if now is None:
        return
    # a stranger can copy the marker
    mine = [c for c in pr["comments"]["nodes"]
            if c["author"] and c["author"]["__typename"] == "Bot" and MARKER.match(c["body"])]
    before, told = MARKER.match(mine[-1]["body"]).groups() if mine else ("none", "none")
    if now == "merged" and before in ("none", "merged"):
        return

    loud = now in LOUD and now != told
    # after good news, the next problem is a new one
    told = now if now in LOUD else "none" if now in ("green", "approved") else told
    body = f"<!-- helper-bot {now} {told} -->\n" + message(pr, now, repo)
    if mine and mine[-1]["body"].strip() == body.strip():
        return

    print(f"#{pr['number']}: {before} -> {now}, {'new comment' if loud or not mine else 'changed comment'}")
    if dry_run:
        print(body + "\n")
        return
    comments = f"repos/{repo}/issues/{pr['number']}/comments"
    if mine and not loud:
        gh("-X", "PATCH", f"repos/{repo}/issues/comments/{mine[-1]['databaseId']}", "-f", f"body={body}", token=token)
        return
    gh(comments, "-f", f"body={body}", token=token)
    for old in mine:
        gh("-X", "DELETE", f"repos/{repo}/issues/comments/{old['databaseId']}", token=token)


def main():
    if sys.argv[1:] not in ([], ["--dry-run"]):
        sys.exit(__doc__)
    repo = os.environ["GH_REPO"]
    yesterday = f"{datetime.now(timezone.utc) - timedelta(days=1):%Y-%m-%dT%H:%M:%SZ}"
    opened, done = pull_requests(repo)
    problems = 0
    for pr in opened + [pr for pr in done if pr["mergedAt"] > yesterday]:
        author = pr["author"]
        if not author or author["__typename"] != "User" or pr["authorAssociation"] in MAINTAINERS:
            continue
        try:
            update(pr, repo, os.environ.get("BOT_TOKEN"), bool(sys.argv[1:]))
        except subprocess.CalledProcessError as error:
            # the others should get their comment anyway
            print(f"::error::#{pr['number']}: {error}")
            problems += 1
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
