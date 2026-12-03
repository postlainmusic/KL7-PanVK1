# Android app module map
- `build.gradle.kts`: Android app config and native CMake linkage, version 0.1.0-dev, arm64 only, copied original app icon into generated resources.
- `src/main/AndroidManifest.xml`: fullscreen landscape Activity, GLES2 requirement, no privileged permissions.
- `src/main/java/com/postlain/launcher/MainActivity.kt`: GLSurfaceView developer harness, Java-to-JNI frame and input bridge.
- `ANDROID_APP_RULES.md`: launch/presentation/branding limits.

- ConsoleOverlay.kt: Android-side text/logo/bootstrap presentation of real Launcher snapshot, not fake library data; touchable tabs and session-only motion setting.
- MainActivity queues nativeSnapshot on GL thread; visual state is updated on UI thread.

- Developer Preview display uses custom Android Canvas overlay, not old Android AlertDialog-based app shell. For signed updates, persistent signing continuity remains required; current debug signer is not a production identity.

- Native launch themes in `src/main/res/values*/styles.xml` keep system startup and Android 12+ splash on dark POSTLAIN surfaces before GL/Canvas readiness. The application label is POSTLAIN LAUNCHER; developer package ID remains unchanged.

- Active presentation migrated from custom Canvas to original legacy View hierarchy adapted to new C++ Foundation/Controller/JNI, not the old CorePro host.
