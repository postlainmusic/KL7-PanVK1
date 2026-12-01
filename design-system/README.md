# POSTLAIN EXPERIENCE · active Android R&D

The current source of truth is `design-system/contract.json` -> generated `ExperienceTokens` -> `platform/experience` -> Android rendering code. `ci/verify_ui_sync.py` checks the source and geometry contracts. PRISM and LINGUA own theme and language.

Portable `ExperienceLayout` implements adaptive gallery geometry and `ExperienceFocus` implements edge-push and grid movement. `ExperienceScene` stores shared cinematic colors and reference-space HOME metrics. Android `ConsoleHost.ux()/uy()` scales its coordinates with the active viewport; the presence of reference values does not mean Android ignores display size.

Android HOME consumes ExperienceScene constants and actual UI code. Shared geometry/focus tests are source or JDK evidence, not screenshots, controller end-to-end tests or playback acceptance. Theme/Lingua and media integration must be assessed on-device.

**Windows product and Windows CI were retired on 2026-12-01.** Earlier Windows preview documentation is historical evidence only. There is no active Windows app, Windows workflow or Windows EXE acceptance. Existing portable Java contracts remain for potential future multiplatform work, without claiming an implemented desktop renderer.

Do not replace proven Android UI based only on static heuristics; measure actual overflow, accessibility, focus and frame times before rewriting. Preserve user-approved POSTLAIN P branding.
