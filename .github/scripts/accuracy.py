#!/usr/bin/env python3
"""Counts the verdicts in docs/accuracy.csv and writes them into the table of docs/accuracy.md.

  accuracy.py            updates the table
  accuracy.py check      fails when the table and the list say something different
"""
import csv
import sys
from collections import Counter
from pathlib import Path

PAGE = Path("docs/accuracy.md")
LIST = Path("docs/accuracy.csv")
VERDICTS = ["right", "harmless", "wrong"]
OPT_IN = ["HM-SRC-002", "HM-SRC-003"]


def row(title, findings):
    count = Counter(f["verdict"] for f in findings)
    return f"| {title} | {len(findings)} | " + " | ".join(str(count[v]) for v in VERDICTS) + " |"


def table(findings):
    unknown = {f["verdict"] for f in findings} - set(VERDICTS)
    if unknown:
        sys.exit(f"{LIST} has an unknown verdict: {', '.join(sorted(unknown))}")
    rows = ["| | Findings | Right | Harmless | Wrong |", "|---|---:|---:|---:|---:|"]
    for rule in sorted({f["rule"] for f in findings}):
        title = f"[`{rule}`](rules/{rule}.md)" + (" (opt-in)" if rule in OPT_IN else "")
        rows.append(row(title, [f for f in findings if f["rule"] == rule]))
    rows.append(row("**All**", findings))
    rows.append(row("**On by default**", [f for f in findings if f["rule"] not in OPT_IN]))
    rows.append(row("**Errors, which fail a build**", [f for f in findings if f["severity"] == "ERROR"]))
    return "\n".join(rows)


with LIST.open(encoding="utf-8", newline="") as file:
    wanted = table(list(csv.DictReader(file)))
old = PAGE.read_text(encoding="utf-8")
start, end = "<!-- table -->\n", "<!-- end -->"
if start not in old or end not in old:
    sys.exit(f"{PAGE} needs the lines {start.strip()} and {end}, the table goes between them")
new = old.partition(start)[0] + start + "\n" + wanted + "\n\n" + end + old.partition(end)[2]
if sys.argv[1:] == ["check"]:
    if old != new:
        sys.exit(f"The table in {PAGE} doesn't match {LIST}. Run python3 .github/scripts/accuracy.py")
elif not sys.argv[1:]:
    PAGE.write_text(new, encoding="utf-8", newline="\n")
else:
    sys.exit(__doc__)
