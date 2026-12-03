# Android entrypoint map
- `MainActivity.kt`: surface lifecycle, GL-thread JNI calls, touch/controller input, scoped discovery of launchable installed activities, explicit app launch.
- `ConsoleOverlay.kt`: native snapshot presentation with branded text, focused app label and explicit launch control.

- `ConsoleOverlay.kt`: Blueprint-driven custom native Canvas scene, real installed application icon cards, immersive atmospheric layout, focused Library and System controls (does not reuse old UI).
- `PostlainUpdater.kt`: foreground release check, manifest validation, SHA-256 verified package download, signature/version check and user-consented PackageInstaller. Includes `PostlainUpdateReceiver`.

- MainActivity supports Android scoped icon edge-color sampling, persists native reduced-motion preference across app sessions, hardware gamepad analog/D-pad and shoulder navigation, and layout-in-cutout immersive fullscreen.

- MainActivity: on-device query filtering by displayed app name/package, live result count through native ABI, Triangle/Y search and touch footer entry.

- System diagnostics: Android renderer rolling mean frame time, last error code, device type; export via explicit Android ACTION_SEND. Real app inventory stays local.

- `PostlainSonicEngine.kt`: original procedural short move/confirm/back audio synthesis, asynchronous AudioTrack, throttling, lifecycle cleanup. `MainActivity.kt` holds preference and routing.
- ConsoleOverlay: cinematic focus scaling, true two-row installed-app gallery and reduced-motion-aware procedural atmospheric paths.

- 2026-12-04 visual rebuild: staged optical Home, authentic icon-centered carousel and artwork-safe Library, editorial System, full-width App Hub, responsive header and revised touch hit targets. This is source implementation only; physical device review is mandatory.

- LegacyConsoleOverlay.kt: active View-based backup console migration, native Launcher snapshots/actions; old Canvas ConsoleOverlay.kt is dormant.
- HomeCardRenderer.kt, HomeColorEngine.kt: original glass cards, external focus rings, glow, reflection and icon edge algorithms.
- HomeGlass.kt, HomeArtworkView.kt, MainBackground.kt, AdaptiveArtwork.kt: original environment and genuine-banner/fallback layers.
- ConsoleStatusIcons.kt, ConsoleTabTransition.kt: original controller/status indicators and screen transitions.
