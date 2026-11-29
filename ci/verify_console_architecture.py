#!/usr/bin/env python3
"""Fast structural guard: screen ownership, four-tab console and asset separation."""
from pathlib import Path
import re

root = Path("kl7-gpu-system-app/app/src/main/java/com/postlain/kl7gpusystem")
main = (root / "main/MainActivity.java").read_text(encoding="utf-8")
screens = {"home": "HomeScreen", "library": "LibraryScreen",
           "cinema": "CinemaScreen", "system": "SystemScreen"}
for name, klass in screens.items():
    content = (root / klass.removesuffix("Screen").lower() / (klass + ".java")).read_text(encoding="utf-8")
    if not re.search(r"static void render\(MainActivity host\)", content):
        raise SystemExit(f"{klass}: missing delegated renderer")
    if not re.search(r"void " + name + r"\(\)\s*\{\s*" + klass
                     + r"\.render\(this\);\s*\}", main):
        raise SystemExit(f"MainActivity: {name} must delegate to {klass}")
if 'new String[]{"HOME","CINEMA","LIBRARY","SYSTEM"}' not in main:
    raise SystemExit("Console must present exactly HOME, CINEMA, LIBRARY and SYSTEM")
if not (root / "boot/WelcomeExperience.java").exists():
    raise SystemExit("Welcome experience must be independently maintained")
if not (root / "audio/HomeAudio.java").exists():
    raise SystemExit("Original POSTLAIN UI audio must remain independently maintained")
# Core feature actions must remain in their owning renderer, not in the Activity.
delegates = {
    "HomeScreen": ["loadHomeArtwork", "loadCover", "showHomeOptions",
                   "openHomeOverlay", "closeHomeOverlay", "homeSheet",
                   "homeAction", "showGameDetails"],
    "LibraryScreen": ["showAndroidAppPicker"],
    "CinemaScreen": ["collectVideos", "collectVideosRecursive", "mediaName",
                     "cinemaTogglePlayback", "cinemaSeek", "videoTime",
                     "playMedia", "getMediaSources", "openMediaFolderPicker"],
    "SystemScreen": ["v3SystemRight", "showTimings", "openSystemSection",
                     "systemDetail", "showScaleChoices", "settingRow",
                     "showMediaSources", "systemPanel"],
}
for klass, methods in delegates.items():
    file_content = (root / klass.removesuffix("Screen").lower() / (klass + ".java")).read_text(encoding="utf-8")
    for method in methods:
        if not re.search(r"static\s+\S+\s+" + method +
                         r"\(MainActivity host", file_content):
            raise SystemExit(f"{klass}.{method}: renderer action missing")
        if not re.search(r"\b" + method + r"\([^)]*\)\s*\{\s*"
                         r"(?:return\s+)?" + klass + r"\." + method +
                         r"\(this", main):
            raise SystemExit(f"MainActivity.{method}: missing compatibility delegate")

print("POSTLAIN screen boundaries: PASS")

# Physical ownership and persistent MAIN background.
for folder, classes in {"main":["MainActivity"],"background":["MainBackground","HomeArtworkView","HomeGlass"],"home":["HomeScreen"],"cinema":["CinemaScreen"],"library":["LibraryScreen"],"system":["SystemScreen"],"boot":["WelcomeExperience"],"audio":["HomeAudio"],"core":["GlassMotionView"],"gpu":["DisplayCapability"]}.items():
    for klass in classes:
        assert (root / folder / (klass + ".java")).is_file(), f"Missing {folder}/{klass}"
        assert not (root / (klass + ".java")).exists(), f"Duplicate {klass}"
assert "shell.addView(mainBackground" in main
assert "stage.removeAllViews()" in main
