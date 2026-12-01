#!/usr/bin/env python3
"""CINEMA GOAL 01/02 source invariants; visual/physical approval stays a separate gate."""
from pathlib import Path
import re

ROOT=Path(__file__).resolve().parent.parent
# Historic Cinema feature test. During SUSPENDED, no Cinema feature is built.
import json
import sys
states = json.loads((ROOT / "ci/forge/module_lifecycle.json").read_text(encoding="utf-8"))
if states["modules"].get("cinema") == "SUSPENDED":
    print("SKIPPED: Cinema feature contract is suspended; launcher placeholder is validated separately")
    sys.exit(0)
CINEMA=ROOT/"kl7-gpu-system-app/modules/cinema/src/main/java/com/postlain/kl7gpusystem"
BROWSE=(CINEMA/"CinemaWorkspace.java").read_text(encoding="utf-8")
PLAYER=(CINEMA/"CinemaYouTube.java").read_text(encoding="utf-8")
SHELL=(ROOT/"kl7-gpu-system-app/modules/android-host/src/main/java/com/postlain/kl7gpusystem/ConsoleHost.java").read_text(encoding="utf-8")
SERVICE=(CINEMA/"CinemaYouTubeService.java").read_text(encoding="utf-8")
WORKER=(ROOT/"services/youtube-worker/src/index.js").read_text(encoding="utf-8")

def require(predicate, message):
    if not predicate:
        raise AssertionError(message)

# GOAL 01: immersive, single-native browse layer, real discovery and correct art.
require("host.experienceConfig.cinemaSidebarCollapsed" in BROWSE and
        "host.experienceConfig.cinemaSidebarExpanded" in BROWSE,
        "Sidebar must be a compact, expandable focus rail")
require("host.uy(305)" in BROWSE and "GradientDrawable.Orientation.LEFT_RIGHT" in BROWSE,
        "Hero must use a wide cinematic artwork and legible gradient")
require("Math.round(host.ux(301)*9f/16f)" in BROWSE,
        "YouTube video cards must have 16:9 thumbnail")
require("TextUtils.TruncateAt.END" in BROWSE,
        "Titles must truncate instead of overflowing")
require("CinemaYouTubeService.search" in BROWSE and "youtube_recent" in BROWSE,
        "Browse must use real metadata and retain history")
require("CinemaCatalog.read" in BROWSE,
        "Local cinema discovery must remain connected")
require("host.L(" in BROWSE and "host.v3Glass(" in BROWSE,
        "Existing localization/theme adapters must remain connected")

# TV browse regressions from real 1536x681 screenshots.
require('"Account","Search","Home","Explore","Library","Local"' in BROWSE,
        "Main rail must contain six high-level sections only")
require('MAIN_ICONS' in BROWSE and 'DISCOVERY_FILTERS' in BROWSE,
        "Discovery categories must be moved out of the main rail")
require('choose("Explore")' in BROWSE and 'clearResults()' in BROWSE,
        "Explore chips must re-render without stacked workspaces or focus loss")
require('thumbnailHeight+host.uy(29+29)' in BROWSE and
        'thumbnailHeight+host.uy(33+28)' in BROWSE,
        "Card heights must include image, text and padding at actual screen scale")
require("host.experienceConfig.cinemaPaddingBottom" in BROWSE, "Content must clear global controller footer")
require('cinema.section.explore' in BROWSE and 'cinema.section.library' in BROWSE,
        "CINEMA top-level labels must be localized")
require('GradientDrawable.Orientation.TL_BR' in BROWSE,
        "Cinema and missing local thumbnail need an intentional backdrop")
require('activeFilterChip.requestFocus()' in BROWSE,
        "Selected filter must recover controller focus after re-render")

# GOAL 02: no POSTLAIN player chrome over official YouTube UI.
require("controls:1" in PLAYER, "YouTube must own its official controls")
require("enablejsapi:1" in PLAYER and "origin:'https://postlain.com'" in PLAYER,
        "Official iframe API and declared origin required")
require("host.cinemaShellContext(\"PLAYBACK\")" in PLAYER and
        "host.cinemaPlaybackChrome(false)" in PLAYER,
        "Console header/footer must disappear on playback entry")
require("new SeekBar" not in PLAYER and "chrome.addView(" not in PLAYER,
        "No overlapping native YouTube timeline or controls")
require("setUserAgentString(" not in PLAYER and "youtube.com/tv" not in PLAYER,
        "No TV user-agent spoofing or unsupported Leanback bypass")
require("new WebView(" in PLAYER and "https://www.youtube.com/iframe_api" in PLAYER,
        "Official YouTube Android WebView embed must remain")
require("onShowCustomView" in PLAYER and "onHideCustomView" in PLAYER,
        "YouTube fullscreen transitions must be handled")
require("CinemaWorkspace.resume(host)" in PLAYER,
        "Back must restore the native CINEMA workspace")
require("host.postlainPlaybackState(CinemaPlayer.active(host))" in PLAYER,
        "End of YouTube playback must not interrupt local playback state")
require("youtube_recent" in PLAYER and "youtube_last_startup_ms" in PLAYER,
        "Recent list and startup diagnostics must remain")
require("if(cinemaPlayerActive())" in SHELL,
        "Console host must continue routing player input")
require("DEFAULT_ENDPOINT=\"https://postlain-cinema-api.postlain-music.workers.dev\"" in SERVICE,
        "Cloudflare discovery endpoint must remain wired")
require("env.YOUTUBE_API_KEY" in WORKER and "videoEmbeddable:\"true\"" in WORKER,
        "Metadata must use official API with server-held credentials")

print("CINEMA GOAL 01/02 STRUCTURAL CONTRACT: PASS")
print("NOTE: Static check does not certify pixel rendering, YouTube TV UI, or device playback.")
