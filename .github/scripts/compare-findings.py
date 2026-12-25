#!/usr/bin/env python3
"""Compares two folders of reports from collect-findings.sh and prints the differences as Markdown."""
import json
import sys
from collections import Counter
from pathlib import Path

LIMIT = 30
CRASH = "threw an unexpected exception"
# the machines of github are not equally fast all the time, so small differences say nothing
SLOWER = 1.3
SLOWER_SECONDS = 2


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


def seconds(folder, name):
    file = folder / f"{name}.seconds"
    return float(file.read_text()) if file.exists() else None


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
rows, details, slower, counts = [], [], [], []
for name in sorted({log.stem for folder in (before, after) for log in folder.glob("*.log")}):
    old, new = before / f"{name}.json", after / f"{name}.json"
    crashed = crashes(after / f"{name}.log") > crashes(before / f"{name}.log")
    if not new.exists() or crashed:
        broken = broken or old.exists()
        rows.append(f"| {name} | | | | **{'a check crashed' if crashed else 'no report'}** | | |")
        continue
    a, b = findings(old) if old.exists() else Counter(), findings(new)
    was, now = seconds(before, name), seconds(after, name)
    times = " | ".join("" if t is None else f"{t:.1f} s" for t in (was, now))
    rows.append(f"| {name} | {a.total()} | {b.total()} | {(b - a).total()} | {(a - b).total()} | {times} |")
    counts.append(f"{name}: {(b - a).total()} new, {(a - b).total()} gone")
    if was and now and now > was * SLOWER and now - was > SLOWER_SECONDS:
        slower.append(f"{name} takes {now:.1f} seconds instead of {was:.1f}")
    if a != b:
        details.append((name, b - a, a - b))

print("## Findings in real projects\n")
print("| Project | Before | After | New | Gone | Time before | Time after |\n|---|---|---|---|---|---|---|")
print("\n".join(rows))
if not details and not broken:
    print("\nThis change makes no difference for these projects.")
for name, added, removed in details:
    print(f"\n### {name}")
    show("New", added)
    show("Gone", removed)

if slower:
    print("\n**Slower than before:** " + ", ".join(slower) + ". Please look whether it has to be.")
    # github shows it on the pull request
    print("::warning title=Slower than before::" + ", ".join(slower), file=sys.stderr)

# the helper bot reads this one, see impact() there
print("::notice title=Findings in real projects::" + "; ".join(counts), file=sys.stderr)

# a difference is for a person to judge, a crash is not
sys.exit(1 if broken else 0)
