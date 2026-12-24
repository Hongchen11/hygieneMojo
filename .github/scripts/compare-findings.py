#!/usr/bin/env python3
"""Compares two folders of reports from collect-findings.sh and prints the differences as Markdown."""
import json
import sys
from collections import Counter
from pathlib import Path

LIMIT = 30
CRASH = "threw an unexpected exception"


def findings(report):
    # the message can hold parts of the scanned file, so only the position is used
    result = Counter()
    for finding in json.loads(report.read_text(encoding="utf-8"))["findings"]:
        location = finding.get("location") or {}
        place = location.get("file", "(whole project)")
        if location.get("startLine"):
            place += f":{location['startLine']}"
        result[finding["ruleId"], finding["severity"], place] += 1
    return result


def crashes(log):
    return log.read_text(encoding="utf-8", errors="replace").count(CRASH) if log.exists() else 0


def show(title, changed):
    if not changed:
        return
    print(f"\n**{title}**\n")
    entries = sorted(changed.elements())
    for rule, severity, place in entries[:LIMIT]:
        print(f"- `{rule}` {severity} `{place}`")
    if len(entries) > LIMIT:
        print(f"- and {len(entries) - LIMIT} more")


before, after = Path(sys.argv[1]), Path(sys.argv[2])
broken = False
rows, details = [], []
for name in sorted({log.stem for folder in (before, after) for log in folder.glob("*.log")}):
    old, new = before / f"{name}.json", after / f"{name}.json"
    crashed = crashes(after / f"{name}.log") > crashes(before / f"{name}.log")
    if not new.exists() or crashed:
        broken = broken or old.exists()
        rows.append(f"| {name} | | | | **{'a check crashed' if crashed else 'no report'}** |")
        continue
    a, b = findings(old) if old.exists() else Counter(), findings(new)
    rows.append(f"| {name} | {a.total()} | {b.total()} | {(b - a).total()} | {(a - b).total()} |")
    if a != b:
        details.append((name, b - a, a - b))

print("## Findings in real projects\n")
print("| Project | Before | After | New | Gone |\n|---|---|---|---|---|")
print("\n".join(rows))
if not details and not broken:
    print("\nThis change makes no difference for these projects.")
for name, added, removed in details:
    print(f"\n### {name}")
    show("New", added)
    show("Gone", removed)

# a difference is for a person to judge, a crash is not
sys.exit(1 if broken else 0)
