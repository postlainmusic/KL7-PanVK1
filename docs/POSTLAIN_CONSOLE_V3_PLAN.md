# POSTLAIN CONSOLE V3 | Visual Implementation Plan

Source branch: `postlain-console-rebuild` (working app baseline). Implementation branch: `postlain-console-v3-visual`. Keep original default branch unchanged until on-device visual acceptance.

## Visual source of truth
The three user-approved generated concepts in the 2026-11-29 chat (Home, System, Welcome). Treat these images as visual targets, **not** downloadable app UI screenshots or proof of APK fidelity. The exact POSTLAIN metallic P drawable already bundled in the Android app is the logo source.

## Priorities / deliverables

P0: Functional and visible in real Android APK
- One landscape console shell with exactly Home, Library, System. Android clock at the far-right safe inset.
- Animated frosted-glass gradient backdrop (hardware Canvas gradients, gently drifting glass ribbons). Respect Reduce Motion toggle and device thermal limitations. Avoid expensive live framebuffer blur.
- Welcome: P logo only, no greeting text; gradient background slowly moves, fade-in, soft startup sound, then coordinated fade-out to Home. No spinner or separator.
- Home: selected game tile larger than neighbors, smooth scale/focus and horizontal strip; selected game's art fills hero, fallback to bundled premium landscape, text and Play button overlay. Real app launch preserved; persistent last-focused title and user-supplied artwork.
- System: left category navigation; right pane shows live settings for currently selected category without leaving the screen. Keep underlying settings and benchmark actions usable. No "Made for the way you play" slogan.
- Library: artwork-first poster grid, readable focus and search/add/sort, uses saved game artwork when available, does not force phone app icons as full-cover backgrounds.

P1: Polish
- Background crossfade between games, cover extraction metadata / curated artwork fallback, crisp icons and typography, focus/audible navigation.
- Screen-by-screen measurements against approved reference at 16:9, 1024x540 and 812x360 landscape.
- Measure frame time with existing counters; downgrade effects on slower devices.

P2: Proof / release
- GitHub Actions compiles from V3 branch; inspect job output.
- Real APK install and screenshots on TECNO KL7 for Home, System, Welcome. Compare with user-approved concepts and iterate. Compile success is *not* a visual pass.
- Explicitly mark anything missing: original AAA key art cannot be faithfully reproduced by a single gradient; game-specific cover art depends on available artwork. Do not use the composited UI concept as a fullscreen UI texture.
- No merge until user accepts the on-device screenshots.

## Definition of done
- Native Android screen visually evokes three supplied concepts on device, layouts legible and controller navigable, artwork stays discrete from the UI, startup clean and smooth, existing game launch and GPU diagnostic functions still accessible, zero UI crashes.
