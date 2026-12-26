#!/usr/bin/env python3
"""Fills docs/contributors.md with everyone who has a merged pull request, and draws the picture for the README and the badges.

  GH_REPO=HygieneLabs/hygieneMojo contributors.py

website.yml runs it before it builds the pages, so the list is new after each merge. Nothing of it is committed.
The maintainers are the people in .github/CODEOWNERS. Needs gh with a token.
"""
import base64
import os
import re
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from html import escape
from pathlib import Path

from badge import badge
from pulls import gh

PAGE = Path("docs/contributors.md")
PICTURE = Path("docs/images/contributors.svg")
BADGES = Path("docs/badges")
START, END = "<!-- people -->\n", "<!-- end -->"

QUERY = """query($owner: String!, $name: String!, $after: String) { repository(owner: $owner, name: $name) {
  pullRequests(states: MERGED, first: 100, after: $after, orderBy: {field: CREATED_AT, direction: ASC}) {
    pageInfo { hasNextPage endCursor }
    nodes { mergedAt author { login __typename avatarUrl(size: 160) ... on User { name } } } } } }"""

WIDTH, EDGE = 840, 32
BIG, SMALL, GAP = 84, 54, 14
IN_A_ROW = (WIDTH - 2 * EDGE + GAP) // (SMALL + GAP)
ROWS = 4


def people(repo):
    """One entry per person, the one with the oldest merged pull request first. A ranking would only reward quantity."""
    owner, name = repo.split("/")
    after, found = [], {}
    while True:
        page = gh("graphql", "-f", f"query={QUERY}", "-f", f"owner={owner}", "-f", f"name={name}", *after)["data"]["repository"]["pullRequests"]
        for pr in page["nodes"]:
            # bots, and accounts that don't exist anymore
            if not pr["author"] or pr["author"]["__typename"] != "User":
                continue
            person = found.setdefault(pr["author"]["login"], {**pr["author"], "merged": []})
            person["merged"].append(pr["mergedAt"])
        if not page["pageInfo"]["hasNextPage"]:
            return sorted(found.values(), key=lambda p: min(p["merged"]))
        after = ["-f", f"after={page['pageInfo']['endCursor']}"]


def maintainers():
    owners = re.sub(r"#.*", "", Path(".github/CODEOWNERS").read_text(encoding="utf-8"))
    # @organization/team is no person
    return {login.lower() for login in re.findall(r"(?<!\S)@([\w-]+)(?!\S)", owners)}


def card(person, repo, tag=""):
    login, count = person["login"], len(person["merged"])
    name = escape(person["name"] or login) if tag else f"@{login}"
    work = f"https://github.com/{repo}/pulls?q=is%3Apr+is%3Amerged+author%3A{login}"
    return (f'<li><a href="https://github.com/{login}"><img src="{escape(person["avatarUrl"])}" alt="" width="80" height="80" loading="lazy">'
            f'<strong>{name}</strong></a>{tag}<a href="{work}">{count} pull request{"s" if count > 1 else ""}</a></li>')


def cards(leading, others, repo):
    parts = ['<ul class="people people--leading">']
    parts += [card(p, repo, '<span class="tag">Maintainer</span>') for p in leading]
    parts += ["</ul>", '<ul class="people">'] + [card(p, repo) for p in others] + ["</ul>"]
    return "\n".join(parts)


def avatar(person):
    """The picture as part of the svg, because an svg in a README can't load anything."""
    for wait in (2, 5, 0):
        try:
            with urllib.request.urlopen(person["avatarUrl"], timeout=20) as answer:
                kind, data = answer.headers.get_content_type(), answer.read()
            if kind in ("image/png", "image/jpeg", "image/gif", "image/webp"):
                return f"data:{kind};base64,{base64.b64encode(data).decode()}"
            break
        except OSError as error:
            print(f"::warning::the picture of {person['login']}: {error}")
            time.sleep(wait)
    return None


def face(person, x, y, size, ring):
    picture, half = person["picture"], size / 2
    inside = (f'<image href="{picture}" width="{size}" height="{size}" clip-path="url(#c{size})"/>' if picture else
              f'<circle cx="{half}" cy="{half}" r="{half}" fill="#2a1a2c"/>'
              f'<text x="{half}" y="{half}" dy=".35em" text-anchor="middle" font-size="{half}">{person["login"][0].upper()}</text>')
    return (f'<g transform="translate({x} {y})"><title>{person["login"]}</title>{inside}'
            f'<circle cx="{half}" cy="{half}" r="{half + 1}" fill="none" stroke="url(#glow)" stroke-width="{ring}"/></g>')


def picture(leading, others):
    parts, y = [], EDGE
    for person in leading:
        name = person["name"] or person["login"]
        parts.append(face(person, EDGE, y, BIG, 4))
        parts.append(f'<text x="{EDGE + BIG + 22}" y="{y + 36}" font-size="24" font-weight="700">{escape(name)}</text>')
        parts.append(f'<rect x="{EDGE + BIG + 22}" y="{y + 49}" width="98" height="26" rx="13" fill="url(#glow)"/>')
        parts.append(f'<text x="{EDGE + BIG + 71}" y="{y + 67}" font-size="14" font-weight="650" text-anchor="middle" fill="#1c0b0c">Maintainer</text>')
        y += BIG + 24

    # the last place says how many more there are
    room = IN_A_ROW * ROWS
    shown = others if len(others) <= room else others[:room - 1]
    for i, person in enumerate(shown):
        parts.append(face(person, EDGE + i % IN_A_ROW * (SMALL + GAP), y + i // IN_A_ROW * (SMALL + GAP), SMALL, 2))
    if len(shown) < len(others):
        x, last = EDGE + (IN_A_ROW - 1) * (SMALL + GAP), y + (ROWS - 1) * (SMALL + GAP)
        parts.append(f'<text x="{x + SMALL / 2}" y="{last + SMALL / 2}" dy=".35em" text-anchor="middle" font-size="18" font-weight="650">+{len(others) - len(shown)}</text>')
    rows = -(-min(len(others), room) // IN_A_ROW)
    height = y + rows * (SMALL + GAP) - GAP + EDGE if rows else y - 24 + EDGE

    clips = "".join(f'<clipPath id="c{s}"><circle cx="{s / 2}" cy="{s / 2}" r="{s / 2}"/></clipPath>' for s in (BIG, SMALL))
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {WIDTH} {height}" width="{WIDTH}" height="{height}" role="img"'
            f' font-family="system-ui, -apple-system, Segoe UI, sans-serif" fill="#fff">\n<title>The people who work on HygieneMojo</title>\n'
            '<defs><linearGradient id="glow" x2="1" y2=".4"><stop stop-color="#ffb84d"/><stop offset=".45" stop-color="#ff7f45"/>'
            '<stop offset="1" stop-color="#ff3d7f"/></linearGradient>'
            '<radialGradient id="light" cx="1" cy="0" r=".9"><stop stop-color="#be3228" stop-opacity=".5"/>'
            f'<stop offset="1" stop-color="#be3228" stop-opacity="0"/></radialGradient>{clips}</defs>\n'
            f'<rect width="{WIDTH}" height="{height}" rx="18" fill="#09060b"/><rect width="{WIDTH}" height="{height}" rx="18" fill="url(#light)"/>\n'
            + "\n".join(parts) + "\n</svg>\n")


def write_badges(leading, others):
    """One for each person, always the same kind. The first merge counts, a number on it would only reward quantity."""
    BADGES.mkdir(exist_ok=True)
    for role, group in (("Maintainer", leading), ("Contributor", others)):
        for person in group:
            name = person["name"] if role == "Maintainer" and person["name"] else person["login"]
            since = f"{datetime.fromisoformat(min(person['merged']).replace('Z', '+00:00')):%B %Y}"
            (BADGES / f"{person['login']}.svg").write_text(badge(name, role, since, person["picture"]), encoding="utf-8", newline="\n")


def main():
    if len(sys.argv) > 1:
        sys.exit(__doc__)
    repo, leads = os.environ["GH_REPO"], maintainers()
    everyone = people(repo)
    with ThreadPoolExecutor(8) as pool:
        for person, found in zip(everyone, pool.map(avatar, everyone)):
            person["picture"] = found
    leading = [p for p in everyone if p["login"].lower() in leads]
    others = [p for p in everyone if p["login"].lower() not in leads]

    text = PAGE.read_text(encoding="utf-8")
    if START not in text or END not in text:
        sys.exit(f"{PAGE} needs the lines {START.strip()} and {END}, the list goes between them")
    text = text.partition(START)[0] + START + "\n" + cards(leading, others, repo) + "\n\n" + END + text.partition(END)[2]
    PAGE.write_text(text, encoding="utf-8", newline="\n")
    PICTURE.write_text(picture(leading, others), encoding="utf-8", newline="\n")
    write_badges(leading, others)
    print(f"{len(leading)} maintainers, {len(others)} contributors")


if __name__ == "__main__":
    main()
