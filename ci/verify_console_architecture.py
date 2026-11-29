#!/usr/bin/env python3
"""Fast structural guard: screen ownership, three-tab console and asset separation."""
from pathlib import Path
import re

root = Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem")
main = (root / "MainActivity.java").read_text(encoding="utf-8")
screens = {"home": "HomeScreen", "library": "LibraryScreen",
           "cinema": "CinemaScreen", "system": "SystemScreen"}
for name, klass in screens.items():
    content = (root / (klass + ".java")).read_text(encoding="utf-8")
    if not re.search(r"static void render\(MainActivity host\)", content):
        raise SystemExit(f"{klass}: missing delegated renderer")
    if not re.search(r"void " + name + r"\(\)\s*\{\s*" + klass
                     + r"\.render\(this\);\s*\}", main):
        raise SystemExit(f"MainActivity: {name} must delegate to {klass}")
if 'new String[]{"HOME","LIBRARY","SYSTEM"}' not in main:
    raise SystemExit("Console must present exactly HOME, LIBRARY and SYSTEM")
if not (root / "WelcomeExperience.java").exists():
    raise SystemExit("Welcome experience must be independently maintained")
if not (root / "HomeAudio.java").exists():
    raise SystemExit("Original POSTLAIN UI audio must remain independently maintained")
print("POSTLAIN screen boundaries: PASS")
