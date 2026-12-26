"""Draws the badge that contributors get for their profile."""
import re
from html import escape
from pathlib import Path

LOGO = Path("website/assets/logo.svg")
WIDTH, HEIGHT = 840, 260
# where the name starts, and how much room it has before the logo
LEFT, ROOM, SIZE = 286, 396, 46

COLORS = """<linearGradient id="ring" x2=".35" y2="1"><stop stop-color="#ffd58a"/><stop offset=".4" stop-color="#ff9a4d"/><stop offset="1" stop-color="#ff3d7f"/></linearGradient>
<linearGradient id="glow" x2="1"><stop stop-color="#ffb84d"/><stop offset=".45" stop-color="#ff7f45"/><stop offset="1" stop-color="#ff3d7f"/></linearGradient>
<radialGradient id="warm" gradientUnits="userSpaceOnUse" cx="146" cy="130" r="420"><stop stop-color="#c4452a" stop-opacity=".5"/><stop offset="1" stop-color="#c4452a" stop-opacity="0"/></radialGradient>
<radialGradient id="red" gradientUnits="userSpaceOnUse" cx="840" cy="250" r="360"><stop stop-color="#a3123f" stop-opacity=".45"/><stop offset="1" stop-color="#a3123f" stop-opacity="0"/></radialGradient>
<filter id="blur" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="14"/></filter>
<clipPath id="face"><circle cx="146" cy="130" r="76"/></clipPath><clipPath id="card"><rect width="840" height="260" rx="22"/></clipPath>"""

# x, y, length, color
STREAKS = [(470, 36, 120, "#ffb84d"), (618, 58, 70, "#ff5675"), (300, 30, 64, "#ffb84d"), (560, 226, 150, "#ff7f45"),
           (292, 232, 96, "#ff5675"), (742, 206, 60, "#ffb84d"), (-10, 28, 70, "#8d6f96"), (-10, 236, 54, "#8d6f96")]

GATE = """<circle cx="146" cy="130" r="80" fill="none" stroke="url(#ring)" stroke-width="8"/>
<circle cx="146" cy="130" r="79.5" fill="none" stroke="#fff3df" stroke-width="2.4" opacity=".95"/>
<circle cx="146" cy="130" r="93" fill="none" stroke="url(#ring)" stroke-width="4" stroke-dasharray="17 15" stroke-linecap="round" opacity=".8"/>
<circle cx="146" cy="130" r="101" fill="none" stroke="#ff9a4d" stroke-width="1.2" stroke-dasharray="4 5" opacity=".55"/>"""


def font_size(name):
    """Small enough for a long name. Every computer has another font, so this is a careful guess and not a measurement."""
    wide = sum(.4 if c in "fijlrtI1-. '" else 1 if c in "mwMW" or ord(c) > 0x2e80 else .78 if c.isupper() else .64 for c in name)
    return min(SIZE, int(ROOM / wide))


def badge(name, role, since, picture):
    """picture is a data: address, because an svg in a README can't load anything. It can be None."""
    inside = (f'<image href="{picture}" x="70" y="54" width="152" height="152" clip-path="url(#face)" preserveAspectRatio="xMidYMid slice"/>'
              if picture else f'<text x="146" y="130" dy=".35em" text-anchor="middle" font-size="76" font-weight="700">{escape(name[0].upper())}</text>')
    streaks = "".join(f'<path d="M{x} {y}h{length}" stroke="{color}" stroke-width="2" stroke-linecap="round" opacity=".38"/>'
                      for x, y, length, color in STREAKS)
    logo = re.sub("<svg ", '<svg x="700" y="80" width="100" height="100" ', LOGO.read_text(encoding="utf-8").strip(), count=1)
    # a third smaller than it is drawn, so that it stays sharp and doesn't fill a whole profile
    return f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {WIDTH} {HEIGHT}" width="{WIDTH * 2 // 3}" height="{HEIGHT * 2 // 3}" role="img" font-family="system-ui, -apple-system, Segoe UI, sans-serif" fill="#fff">
<title>HygieneMojo: {escape(name)}, {role.lower()} since {since}</title>
<defs>{COLORS}</defs>
<g clip-path="url(#card)"><rect width="{WIDTH}" height="{HEIGHT}" fill="#0c070e"/><rect width="{WIDTH}" height="{HEIGHT}" fill="url(#warm)"/><rect width="{WIDTH}" height="{HEIGHT}" fill="url(#red)"/>
{streaks}
<circle cx="146" cy="130" r="82" fill="none" stroke="url(#ring)" stroke-width="26" opacity=".55" filter="url(#blur)"/><circle cx="146" cy="130" r="76" fill="#170d18"/>
{inside}
{GATE}
<text x="{LEFT}" y="118" font-size="{font_size(name)}" font-weight="700" letter-spacing="-.5">{escape(name)}</text>
<rect x="{LEFT}" y="146" width="152" height="36" rx="18" fill="url(#glow)"/><text x="{LEFT + 76}" y="170.5" font-size="18" font-weight="700" text-anchor="middle" fill="#1c0b0c">{role}</text>
<text x="{LEFT + 168}" y="170.5" font-size="19" fill="#d9c6d3">since {since}</text>
{logo}</g>
<rect x="1" y="1" width="{WIDTH - 2}" height="{HEIGHT - 2}" rx="21" fill="none" stroke="url(#glow)" stroke-width="2" opacity=".55"/>
</svg>
"""
