#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Puts the README's screenshots in a phone frame.

Render the screenshot tests first, then run this from the repository root:

    ./gradlew :app:testGithubDebugUnitTest --tests '*ScreenshotTest' -Proborazzi.test.record=true
    python3 docs/screenshots/frame.py

Needs Pillow (pip install pillow).
"""
from pathlib import Path

from PIL import Image, ImageDraw

SRC = Path("app/build/outputs/roborazzi")
OUT = Path(__file__).parent

# Output name and the phone-sized screenshot it comes from, in the README's order. The tests
# render at the Pixel 2 XL's 411 x 823 dp and scroll the page themselves, so the top bar and the
# tabs along the bottom stay in shot.
SHOTS = {
    "tv-page": "40_readme_tv_page",
    "debloat": "20_readme_debloat",
    "now-playing": "41_readme_playing",
    "player": "42_readme_player",
    "install-file": "43_readme_install_file",
    "tweaks": "29_readme_tweaks",
    "choose-launcher": "47_readme_choose_launcher",
    "home": "30_readme_home",
    "advanced-monitor": "31_readme_this_tv",
    "send": "25_readme_send",
    "who-has-access": "45_readme_access",
    "shell": "35_readme_shell",
}

DP = 3  # the tests render at xxhdpi
SCREEN_DP = 823  # the Pixel 2 XL's 411 x 823 dp

# A Pixel 2 XL: thin sides, even top and bottom bezels with a speaker slot in each, the front
# camera left of the top one. Sizes in output pixels, for a screen WIDTH wide.
WIDTH = 540  # screen width in the output; GitHub shows it at about half that
STATUS = 30  # status bar height
SIDE = 18
END = 70  # top and bottom bezel
RADIUS = 22  # the screen's corners
BODY = (24, 24, 27, 255)
SLOT = (52, 52, 58, 255)


def frame(src: Path) -> Image.Image:
    shot = Image.open(src).convert("RGB")
    shot = shot.crop((0, 0, shot.width, min(shot.height, SCREEN_DP * DP)))
    shot = shot.resize((WIDTH, shot.height * WIDTH // shot.width), Image.LANCZOS)

    # A status bar in the app's own top colour, as on a phone.
    screen = Image.new("RGB", (WIDTH, shot.height + STATUS), shot.getpixel((2, 2)))
    screen.paste(shot, (0, STATUS))
    w, h = screen.size

    out = Image.new("RGBA", (w + 2 * SIDE, h + 2 * END), (0, 0, 0, 0))
    d = ImageDraw.Draw(out)
    d.rounded_rectangle((0, 0, out.width - 1, out.height - 1), 64, fill=BODY)
    mask = Image.new("L", screen.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, w - 1, h - 1), RADIUS, fill=255)
    out.paste(screen, (SIDE, END), mask)
    cx, slot = out.width // 2, (180, 8)
    for cy in (END // 2, out.height - END // 2):
        d.rounded_rectangle((cx - slot[0] // 2, cy - slot[1] // 2, cx + slot[0] // 2, cy + slot[1] // 2), slot[1] // 2, fill=SLOT)
    r = 9
    d.ellipse((cx - 150 - r, END // 2 - r, cx - 150 + r, END // 2 + r), fill=SLOT)
    return out


if __name__ == "__main__":
    for name, src in SHOTS.items():
        frame(SRC / f"{src}.png").save(OUT / f"{name}.png", optimize=True)
        print(f"{name}.png")
