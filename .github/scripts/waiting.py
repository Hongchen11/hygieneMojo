#!/usr/bin/env python3
"""Labels the pull requests that wait for their author, and takes the label away when the author has answered.

Needs GH_REPO, and gh with a token.
"""
import os
import subprocess

from pulls import pull_requests

LABEL = "waiting for author"


def main():
    for pr in pull_requests(os.environ["GH_REPO"])[0]:
        labelled = LABEL in {label["name"] for label in pr["labels"]["nodes"]}
        if pr["waitsForAuthor"] == labelled:
            continue
        change = ["--remove-label", LABEL, "--remove-label", "inactive"] if labelled else ["--add-label", LABEL]
        subprocess.run(["gh", "pr", "edit", str(pr["number"]), *change], check=True)


if __name__ == "__main__":
    main()
