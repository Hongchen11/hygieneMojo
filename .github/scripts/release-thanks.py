#!/usr/bin/env python3
"""Tells contributors that their work is released: one comment per person, on the newest of their pull requests in it.
Who reported an issue that somebody else fixed gets a comment there.

  release-thanks.py 0.8.0              writes the comments
  release-thanks.py 0.8.0 --dry-run    only prints them

Needs GH_REPO, gh with a token, and a clone with the whole history and all tags. The comments are written with BOT_TOKEN
when it is set. Nobody gets a comment twice when it runs again.
"""
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ElementTree

from pulls import gh

MAINTAINERS = {"OWNER", "MEMBER", "COLLABORATOR"}
QUERY = """query($owner: String!, $name: String!, $after: String) { repository(owner: $owner, name: $name) {
  pullRequests(states: MERGED, first: 50, after: $after, orderBy: {field: UPDATED_AT, direction: DESC}) {
    pageInfo { hasNextPage endCursor }
    nodes { number mergedAt updatedAt authorAssociation author { login __typename } mergeCommit { oid }
      closingIssuesReferences(first: 20) { nodes { number state authorAssociation author { login __typename } } } } } } }"""


def git(*args):
    return subprocess.run(["git", *args], check=True, stdout=subprocess.PIPE, encoding="utf-8").stdout.strip()


def merged_since(date, repo):
    owner, name = repo.split("/")
    after, found = [], []
    while True:
        page = gh("graphql", "-f", f"query={QUERY}", "-f", f"owner={owner}", "-f", f"name={name}", *after)["data"]["repository"]["pullRequests"]
        found += page["nodes"]
        # a pull request can't be updated before it is merged, so the rest is older
        if not page["pageInfo"]["hasNextPage"] or page["nodes"][-1]["updatedAt"] < date:
            return found
        after = ["-f", f"after={page['pageInfo']['endCursor']}"]


def is_contributor(thing):
    return thing["author"] and thing["author"]["__typename"] == "User" and thing["authorAssociation"] not in MAINTAINERS


def plugin():
    pom = ElementTree.parse("pom.xml").getroot()
    return ":".join(pom.findtext(f"{{http://maven.apache.org/POM/4.0.0}}{part}") for part in ("groupId", "artifactId"))


def try_it(version):
    return f"```bash\nmvn {plugin()}:{version}:check\n```"


def thank_author(login, numbers, first, version, repo):
    work = "\n".join(f"- #{n}" for n in numbers)
    return (f"🎉 @{login}, your work is out! **HygieneMojo {version}** is on Maven Central, and this part of it is yours:\n\n{work}\n\n"
            + ("It is the first release with something from you in it. " if first else "")
            + f"Try it in any Maven project:\n\n{try_it(version)}\n\n"
            f"Everything else that changed is in the [release notes](https://github.com/{repo}/releases/tag/v{version}). Thank you!")


def tell_reporter(login, number, version, repo):
    return (f"🎉 @{login}, this is fixed in **HygieneMojo {version}**, which is on Maven Central now (#{number}). Try it with:\n\n"
            f"{try_it(version)}\n\nIf it still happens with {version}, just say so here. Thank you for the report!")


def comments_for(version, repo):
    """Returns the number of a pull request or issue, and the text for it."""
    tag = f"v{version}"
    before = git("describe", "--tags", "--abbrev=0", "--match", "v*", f"{tag}^")
    commits = set(git("rev-list", f"{before}..{tag}").splitlines())
    date = git("log", "-1", "--format=%cd", "--date=format-local:%Y-%m-%dT%H:%M:%SZ", before)
    released = [pr for pr in merged_since(date, repo) if pr["mergeCommit"] and pr["mergeCommit"]["oid"] in commits]

    authors = {}
    for pr in released:
        if is_contributor(pr):
            authors.setdefault(pr["author"]["login"], []).append(pr["number"])
    for login, numbers in authors.items():
        older = gh("graphql", "-f", "query=query($q: String!) { search(type: ISSUE, query: $q) { issueCount } }",
                   "-f", f"q=repo:{repo} is:pr is:merged author:{login} merged:<{date}")["data"]["search"]["issueCount"]
        yield max(numbers), thank_author(login, sorted(numbers), older == 0, version, repo)

    told = set()
    for pr in released:
        for issue in pr["closingIssuesReferences"]["nodes"]:
            # open means that only a part of it is done
            if issue["state"] == "CLOSED" and is_contributor(issue) and issue["author"] != pr["author"] and issue["number"] not in told:
                told.add(issue["number"])
                yield issue["number"], tell_reporter(issue["author"]["login"], pr["number"], version, repo)


def main():
    if len(sys.argv) < 2 or not re.fullmatch(r"\d+\.\d+\.\d+", sys.argv[1]) or sys.argv[2:] not in ([], ["--dry-run"]):
        sys.exit(__doc__)
    version, repo = sys.argv[1], os.environ["GH_REPO"]
    os.environ["TZ"] = "UTC"
    marker = f"<!-- released {version} -->"
    problems = 0
    for number, text in comments_for(version, repo):
        comments = f"repos/{repo}/issues/{number}/comments"
        try:
            if any(c["user"] and c["user"]["type"] == "Bot" and c["body"].startswith(marker) for c in gh(f"{comments}?per_page=100")):
                continue
            print(f"#{number}\n{text}\n" if sys.argv[2:] else f"#{number}: told")
            if not sys.argv[2:]:
                gh(comments, "-f", f"body={marker}\n{text}", token=os.environ.get("BOT_TOKEN"))
        except subprocess.CalledProcessError as error:
            # the others should hear about it anyway
            print(f"::error::#{number}: {error}")
            problems += 1
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
