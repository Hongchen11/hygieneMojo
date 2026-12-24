#!/usr/bin/env python3
"""Every change writes its changelog entry into a file of its own, so that pull requests don't conflict.

  changelog.py check [<commit>]      finds mistakes in changelog.d and shows how the entries will look.
                                     with a commit, also finds entries added to CHANGELOG.md since then
  changelog.py release <version>     moves the entries into a new section of CHANGELOG.md
"""
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

CHANGELOG = Path("CHANGELOG.md")
FOLDER = Path("changelog.d")
SECTIONS = ["added", "changed", "deprecated", "removed", "fixed", "security"]
NAME = re.compile(rf"([A-Za-z0-9][A-Za-z0-9_-]*)\.({'|'.join(SECTIONS)})\.md")
HELP = "changelog.d/README.md shows how"


def files():
    return [f for f in FOLDER.iterdir() if f.name != "README.md"] if FOLDER.is_dir() else []


def problems():
    for file in sorted(files()):
        if file.is_symlink() or not file.is_file() or not NAME.fullmatch(file.name):
            yield file, f"The name has to be like 123.fixed.md, with one of {', '.join(SECTIONS)}. {HELP}"
            continue
        try:
            text = file.read_text(encoding="utf-8").strip()
        except UnicodeDecodeError:
            yield file, "The file isn't UTF-8"
            continue
        if not text:
            yield file, "The file is empty"
        elif re.search(r"^#{1,6} ", text, re.MULTILINE):
            yield file, "Leave out the heading, it comes from the name of the file"


def shape(text):
    return re.findall(r"^## \[.*", text, re.MULTILINE), len(re.findall(r"^[-*] ", text, re.MULTILINE))


def added_by_hand(commit):
    old = subprocess.run(["git", "show", f"{commit}:{CHANGELOG}"], check=True, capture_output=True, encoding="utf-8")
    old_versions, old_entries = shape(old.stdout)
    versions, entries = shape(CHANGELOG.read_text(encoding="utf-8"))
    # a release adds a version, and a correction adds no entry
    return "## [Unreleased]" in versions or (versions == old_versions and entries > old_entries)


def entry(file):
    text = file.read_text(encoding="utf-8").strip()
    return text if text.startswith("- ") else "- " + re.sub(r"\n(?=.)", "\n  ", text)


def by_number(file):
    return [int(part) if part.isdigit() else part for part in re.split(r"(\d+)", file.name)]


def section(title):
    text = f"## {title}\n"
    for name in SECTIONS:
        entries = [entry(f) for f in sorted(files(), key=by_number) if NAME.fullmatch(f.name)[2] == name]
        if entries:
            text += f"\n### {name.capitalize()}\n\n" + "\n".join(entries) + "\n"
    return text


def check(commit=None):
    found = [f"::error file={file}::{problem}" for file, problem in problems()]
    if commit and added_by_hand(commit):
        found.append(f"::error file={CHANGELOG}::Please move your entry from CHANGELOG.md to a file in changelog.d, "
                     f"so that it doesn't conflict with other pull requests. {HELP}")
    if found:
        print("\n".join(found))
        sys.exit(1)
    print(section("Entries for the next release") if files() else "No entries for the next release yet")


def release(version):
    if not re.fullmatch(r"\d+\.\d+\.\d+", version):
        sys.exit(f'"{version}" is not a version such as 0.8.0')
    check()
    text = CHANGELOG.read_text(encoding="utf-8")
    if not files():
        sys.exit("Nothing to release")
    if f"## [{version}]" in text:
        sys.exit(f"CHANGELOG.md already has a section for {version}")
    title = f"[{version}] - {datetime.now(timezone.utc):%Y-%m-%d}"
    before, first, after = text.partition("## [")
    CHANGELOG.write_text(before + section(title) + "\n" + first + after, encoding="utf-8", newline="\n")
    for file in files():
        file.unlink()


if __name__ == "__main__":
    commands = {"check": check, "release": release}
    if len(sys.argv) not in (2, 3) or sys.argv[1] not in commands or sys.argv[1:] == ["release"]:
        sys.exit(__doc__)
    commands[sys.argv[1]](*sys.argv[2:])
