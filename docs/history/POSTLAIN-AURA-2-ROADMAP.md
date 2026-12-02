# POSTLAIN AURA 2.0 — Windows Experience

The native WPF renderer is the normal Windows entry point; Swing is a startup recovery path. The core, collection, LINGUA, and signed CONTINUUM updater remain Java-owned. One branch and the existing PC workflow are used. POSTLAIN retains its own brand and layout rather than copying a console interface.

| Phase | Implementation | Remaining acceptance work |
| --- | --- | --- |
| 1 Architecture | Native WPF shell, bounded command protocol, core lifecycle, collection migration and recovery on unexpected renderer exit | Runtime recovery and repeated relaunch on physical PC |
| 2 Design contract | Shared section order/tokens, Android-style text tabs & selected underline; EN/VI Windows labels | Complete LINGUA catalog and visual comparison with Android |
| 3 Scenes | Focus-driven hero, bounded local artwork and executable-icon cache, original silk, neutral locked Cinema scene | 4K/ultrawide visual QA |
| 4 Motion | Focus scale + hero fade, reduced-motion preference, render-interval sampling | Physical frame-pacing and animation timing |
| 5 Input | XInput/keyboard rail traversal, stable automation IDs, modal focus trap/restore, triggers and mouse | Physical gamepad passes and focus stress |
| 6 Startup | Canonical brand intro; collection readiness or bounded timeout; skip on keyboard/pad | Device cold-start timing and sound check |
| 7 Discovery | Steam default/custom registry roots, validated Epic/GOG discovery, 5-minute foreground refresh, persistent exclusions and manual add | Physical installations, additional safely validated launcher formats |
| 8 Home | Live selected-game hero with play/details, artwork/icon, bounded recent rail, source onboarding | Artwork and empty-state visual review |
| 9 Library | Search, favorites/recent/source filters, 48-item paging, empty and no-match states, artwork and removal | Large-library performance and keyboard/controller QA |
| 10 Cinema | Temporarily locked; shared gate unchanged; no normal player/search UI | Intentionally gated by shared CinemaAvailability; release and provider/controller verification pending |
| 11 Control center | Modal control center, network/controller/game status, clock, default endpoint volume, Windows audio/network/power settings | Audio-device and power policy QA |
| 12 System | Localized grouped settings, language, reduced motion, audio, diagnostics and accessibility IDs | Full translations and accessibility QA |
| 13 PC extensions | Fullscreen and monitor selection, manifest-confirmed Epic/GOG/direct executable tracking, local renderer memory and frame intervals | Physical multi-monitor/DPI QA and unambiguous Steam process identification |
| 14 CONTINUUM | Existing signed updater, in-app status, consented diagnostics and restart | Verify end-to-end upgrade on user PC |
| 15 Release | CI screenshots incl. selected state, 250-game fixture, favorites, PC metrics, 4K/ultrawide layout; packaged bridge lock and modal probes, installer/OTA and provenance | Inspect visual evidence and physical Windows input, update/restart, 4K/ultrawide monitor tests |

A successful build is not a claim of physical-device or complete cross-platform parity. The Cinema lock is shared across platforms and must not be bypassed by a PC renderer. Test fixture content never enters the normal game collection.

## Acceptance boundary

The signed release must pass the existing Windows workflow, including the renderer fixtures, bridge probe, installer and CONTINUUM update checks. The 4K/ultrawide captures are logical render tests, not physical display tests. No UI telemetry is uploaded by the performance view. No exact process-state claim is made for Steam or shortcuts without a validated executable. The Cinema release gate is not reopened by this roadmap work; lock-state visuals use the normal POSTLAIN theme.

Build 51 visual review identified a boxed Home hero, wasted space at the library edge, default light scrollbar and insufficient modal separation. Follow-up removes the card-like hero boundary, uses actual artwork as the scene, tightens grid sizing and cards, adds a dark scroll track and modal scrim, and captures distinct fixture-only artwork to verify selection updates. No generated fixture artwork is distributed to normal users.

The visual fixture now also leaves Cinema locked; no unlocked Cinema or keyboard screenshot is produced during this phase.
