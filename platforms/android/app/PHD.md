# Android application module map
- `build.gradle.kts`: Android arm64 app, SDK/NDK, developer signing policy and protected original icon copy.
- `src/main/AndroidManifest.xml`: landscape Activity, scoped exported MAIN/LAUNCHER package visibility and Android consent settings.
- `src/main/java/com/postlain/launcher/`: real View-based console, input/search/app launch, updater and diagnostics; see nested PHD.
- `src/main/res/values*/styles.xml`: dark platform splash before native activity UI.
- `ANDROID_APP_RULES.md`: current owner-approved View migration and thread safety.
- Debug Preview remains distinct from device-validated or stable release; updater requires signing continuity.
