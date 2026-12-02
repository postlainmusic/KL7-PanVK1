# Big Update implementation tracker

Baseline branch: kl7-panvk-cloud-build-20261128.
Known-good physical GPU baseline: APK #132 / commit 77b15cfc9c4806c09b34495c6f93a243c9dd8a83.
Workflow display name: build APK.

## Audit findings
- One Android module; one 47 KB MainActivity owns welcome, tabs, HOME, CINEMA, LIBRARY, SYSTEM, input and Vulkan diagnostic UI.
- Native PanVK/Vulkan is separate C++17 code and must remain protected.
- AGP 8.7.3, Gradle 8.9, Java 17, compileSdk 35, minSdk 29, targetSdk 35, arm64-v8a.
- No Room, Media3, Kotlin/Compose, WorkManager or app tests at baseline.
- CINEMA only stores SAF folder URIs; no catalog or playback.
- LIBRARY stores selected Android package names; no unified catalog.
- SYSTEM has informational dialogs and incomplete controls.
- Manifest pins sensorLandscape, so portrait Launcher mode is not implemented.
- Welcome duplicated P and used a basic orbital Canvas.
- CI already caches PanVK/Meson/ccache/Gradle and validates APK signature/checksum.

## First integration slice
- [x] Room runtime/compiler and Media3 ExoPlayer/UI/Session dependencies.
- [x] Room entities, DAOs and database for games, media, sources and playback progress.
- [x] Real display mode and 4K capability report.
- [x] Welcome rebuilt around one master P mark.
- [x] Workflow display name renamed to build APK.
- [x] Architecture and release invariants documented.
- [ ] Wire Room repositories into game/media screens.
- [ ] SAF media catalog scanner and persisted grants.
- [ ] Media3 playback, controls and resume.
- [ ] Explicit game enrollment persistence and migrations.
- [ ] Portrait/landscape mode switch.
- [ ] Controller/focus engine and Quick Access.
- [ ] Complete SYSTEM settings and permission center.
- [ ] Finish PS5-derived HOME/CINEMA/LIBRARY.
- [ ] Physical-device validation and release APK.

This slice establishes foundations; it does not claim the complete console is finished.
