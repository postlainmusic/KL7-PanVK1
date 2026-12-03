# Android app module map
- `build.gradle.kts`: Android app config and native CMake linkage, version 0.1.0-dev, arm64 only, copied original app icon into generated resources.
- `src/main/AndroidManifest.xml`: fullscreen landscape Activity, GLES2 requirement, no privileged permissions.
- `src/main/java/com/postlain/launcher/MainActivity.kt`: GLSurfaceView developer harness, Java-to-JNI frame and input bridge.
- `ANDROID_APP_RULES.md`: launch/presentation/branding limits.

- ConsoleOverlay.kt: Android-side text/logo/bootstrap presentation of real Launcher snapshot, not fake library data; touchable tabs and session-only motion setting.
- MainActivity queues nativeSnapshot on GL thread; visual state is updated on UI thread.
