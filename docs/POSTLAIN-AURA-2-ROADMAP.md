# POSTLAIN AURA 2.0 — Windows Experience

The native WPF renderer is the normal Windows entry point; Swing is a startup recovery path. The core, collection, LINGUA, and signed CONTINUUM updater remain Java-owned. One branch and the existing PC workflow are used. POSTLAIN retains its own brand and layout rather than copying a console interface.

| Phase | Implementation | Remaining acceptance work |
| --- | --- | --- |
| 1 Architecture | Native WPF shell, bounded command protocol, core lifecycle, old collection migration | Runtime recovery and repeated relaunch on physical PC |
| 2 Design contract | Shared section order and Experience layout tokens via bridge | Complete LINGUA catalog and visual comparison with Android |
| 3 Scenes | Cinematic hero, actual artwork, animated original silk and distinct Cinema background | 4K/ultrawide visual QA |
| 4 Motion | Focus scale and fade transitions; saved reduced-motion preference | Frame pacing measurement and additional transitions |
| 5 Input | XInput multi-pad, directional and trigger inputs, mouse and keyboard | Physical gamepad passes, deterministic focus recovery |
| 6 Startup | Existing brand, intro, progress cue and skip | Device cold-start timing and sound check |
| 7 Discovery | Existing Steam/Epic/GOG validated discovery, auto-refresh and manual add | Additional launcher manifests and physical game installation coverage |
| 8 Home | Real featured game, rail, onboarding when collection empty | Artwork and empty-state visual review |
| 9 Library | Real search, favorites, recent, sources, artwork and removal actions | Large-library performance and keyboard/controller QA |
| 10 Cinema | YouTube / Local UI, search keyboard, local indexing and official player | Intentionally gated by shared CinemaAvailability; release and provider/controller verification pending |
| 11 Control center | Network/controller state, clock, Windows settings entry points, game state, default endpoint volume | Audio-device and power policy QA |
| 12 System | Grouped settings, language preference, reduced motion, audio, diagnostics | Full translations and accessibility QA |
| 13 PC extensions | Fullscreen, display enumeration, exact executable tracking | Launcher-mediated process tracking and performance metrics |
| 14 CONTINUUM | Existing signed updater, in-app status, consented diagnostics and restart | Verify end-to-end upgrade on user PC |
| 15 Release | CI screenshots (separate small artifact) and packaged two-way bridge probe, installer/OTA smoke and provenance | Inspect screenshots, physical Windows input/playback and rollout verification |

A successful build is not a claim of physical-device or complete cross-platform parity. The Cinema lock is shared across platforms and must not be bypassed by a PC renderer. Test fixture content never enters the normal game collection.
