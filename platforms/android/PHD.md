# Android native platform integration map
- `app/`: Android View-based legacy console with single HandlerThread native Controller bridge, lawful app discovery, controller input, updater and local diagnostics.
- `adapters/`: JNI state tick plus dormant GLES2 reference rendering.
- `build_apk.py`: fail-closed Android APK build and integrity checker.
- `tests/`: offline Android APK preflight regression tests.
- `ANDROID_RULES.md`: platform and brand constraints.
- `build.gradle.kts`, `settings.gradle.kts`: Android-only Gradle project.
- Current public developer APK remains debug-signed; actual KL7 input/performance and in-place install require physical validation.
