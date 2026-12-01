# POSTLAIN Console, Cinema, Theme, Language and Controller Design Rules

Status: approved product requirements, not an assertion of implementation completeness.
Brand: POSTLAIN LAUNCHER. Preserve the **exact** metallic silver P silhouette from the user-approved reference (`1000071178.png`); do not redesign or swap chrome P. Use one coherent visual language, with console-grade typography, cinematic backgrounds and restrained glass/floating layers. Inspiration: PlayStation console navigation, Apple clarity and Netflix/YouTube TV media discovery; never copy protected assets or branding.

## Navigation and canvas
- Console landscape is primary and should be responsive and genuinely fullscreen. Phone portrait is a separate intentional mode. One persistent shell/canvas, one Background Engine, consistent theme and localization across modules.
- Current console header: **HOME | CINEMA | LIBRARY | SYSTEM**. CINEMA may be temporarily hidden in the active build while unfinished; do not resurrect broken UI without acceptance.
- Header includes right-aligned Wi-Fi/controller/time indicators; footer displays contextual controller prompts. Hide shell during true fullscreen playback, then restore state.
- HOME is a curated cinematic showcase with poster/background artwork. LIBRARY is a grid/gallery containing installed Android games/apps and supported user-selected external game folders. SYSTEM includes settings, themes, language, network/update policy and diagnostics.
- Respect approved boot sequence: P centered, shifts left, then P + “Welcome to Postlain Launcher” are centered together; sophisticated spinner/animation, PS5-like original audio; do not repeat the welcome headline inside views.
- Edge-Push/Lazy scrolling: do not center-lock each focused card. Move the viewport only when focus reaches the edge. Preserve focus and scroll across tabs, menus, overlays and Play Store round-trips.
- Avoid white haze, opaque black sub-screens, unnecessary rectangles around cards, blurry focus and low-resolution art. Produce real previews with consistent art treatment. For Android cards lacking a backdrop, let icon occupy about one-third of card and extend edge-sampled surrounding color; external poster cards can be rectangular.
- Avoid hard-coded pixels and accidental Android default focus highlights. Controller focus must be visually clear and accessible, including dialogs, keyboard, install flow and updates.

## Global controller contract
- D-Pad / Analog: navigation; X (✕): Select; Circle (◯): Back; Square (□): Options; Triangle (△): Search; L1/R1: page; L2/R2: seek within playback; Start/Options: context menu.
- Map focus deterministically, keep prompts context-aware, support e-DRA EGP7601 gamepad and other standard Android controllers. Test controller-only paths and touch fallback.
- Do not claim 100% controller support from visible prompts alone; test each actionable widget on a device.

## CINEMA (priority: YouTube and Local only)
- One shared shell/canvas, no opaque app-within-app. Initial 1:3 split: left rail for main sections, right recommendation/content grid. Left sections: Account, Home, Music, Subscriptions, Library, Search and **Local** when applicable. Keep main rail concise.
- Local media via SAF, remembered folder grants, real thumbnails, duration, resolution, orientation/aspect ratio and watch history/categories. Do not fake thumbnails or metadata. Support 16:9, 21:9 and 9:16 correctly with fit/pillarbox/letterbox.
- Search uses a wide TV keyboard across available width; result list is **above** the keyboard, not a tiny list below a narrow mobile keyboard.
- Selecting a video should open a fullscreen player with controller-operable play/pause, scrub, seek, next/prev where applicable, subtitles, quality, audio track and **volume**. Features depend on source/API rights; never fabricate controls that cannot work.
- PiP/resume must preserve playback position and session, not restart the video. Respect platform restrictions and YouTube embed/API/terms; do not promise unauthorized login or total control of third-party UI.
- Cinema remains subject to acceptance; temporary hiding is preferable to shipping crashes, overlaid mobile UI or dead-end controls.

## Theme & Lingua as first-class cores
- Default theme: POSTLAIN. Theme tokens and assets must propagate to existing and future modules. Design-system changes require cross-screen regression.
- Default language: English, with Vietnamese and expandable multi-language architecture. No hard-coded user-visible strings, missing translations, broken plurals, clipped content or layout directions. New modules ship with theme/localization interfaces.
- A visual mockup is not verification; capture genuine device screenshots and controller navigation results.
