# POSTLAIN Product and Design Rules

**Approved requirements, not implemented features.** One consistent metallic silver `P` logo at `assets/branding/appicon.png`; preserve the exact user-approved silhouette. Original cinema-inspired PS5-style console interaction, Apple-like clarity and restrained glass; no imitation of protected assets.

## Product experiences
- Primary landscape Console Mode, optional portrait Phone Mode later. Offer Android HOME role only with user permission. One persistent responsive fullscreen console canvas, dynamic backdrop and coherent transitions. Header: `HOME | CINEMA | LIBRARY | SYSTEM`, status Wi-Fi/controller/time, footer controller prompts. Unfinished Cinema may remain inactive rather than shipping a broken player.
- Startup: cinematic orbit/particles, metallic P at center then shifts left, joint `Welcome to Postlain Launcher` composition, subtle spinner and original sound. Do not duplicate welcome text inside views.
- HOME: curated game art, game hub and clean hero; LIBRARY: apps/games and selected external folders with functional search/filter; SYSTEM: device, updates, diagnostics, theme, language and controller settings. Preserve focus/scroll after overlays, store switching and navigation.
- Cards: square by default, rectangular for real backgrounds/posters; edge-sampled colors, floor reflection, natural depth and readable focus. No flat black slabs, white haze, accidental Android focus boxes or ungrounded preview data. Use actual responsive viewport dimensions.
- Edge-push scrolling: focus stays in visible strip; move viewport only near the edge. Support touch + complete controller-only flows. Focus scale approximately 1.12–1.18× where appropriate, with neighbor behavior and parallax as designed.
- Controller contract: D-pad/analog navigate; ✕ Select, ◯ Back, □ Options, △ Search, L1/R1 jump/page; L2/R2 context-dependent page/seek; deterministic EGP7601 mapping and remapping, accessible prompts and test coverage. Do not claim controller support from labels alone.
- CINEMA, when resumed, prioritizes official YouTube and Local media. Left TV rail with Home/Music/Subscriptions/Library/Search/Local, right grid, genuine recommendations. Fullscreen player has accessible pause, seeking, volume, tracks, subtitles and PiP only where legal/API-supported. Local SAF folders, valid thumbnails/duration/resolution and portrait aspect ratio. Preserve playback/resume; respect YouTube rights and OS restrictions.
- Theme/PRISM must update every module with the same tokens and accessibility. LINGUA defaults to English with Vietnamese and extensible offline translations. No hard-coded visible strings, truncation or missing plurals. New modules declare theme/language compatibility.
- Performance targets are hypotheses, not verified gates: cold start ≤2s, warm ≤500ms, 60 FPS target, P95 frame ≤16.67ms, input ≤100ms, idle PSS ≤150MB and APK ≤50MB. Calibrate with real KL7 workloads and thermal conditions before enforcement.

## Integrity
A mockup, static source reference or compilation is not proof of visual acceptance. Test screens, focus, controller and playback on the real device. Preserve original branding even when refreshing architecture.
