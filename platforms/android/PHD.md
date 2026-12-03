# Android developer integration map
- `app/`: actual Kotlin GLSurfaceView, touch/gamepad input, Android manifest and app module build metadata.
- `adapters/`: JNI native Launcher bridge and GLES2 renderer using the public Experience draw-command API.
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`: Android-only Gradle project, single approved Android-only CI workflow in `.github/workflows/android-build.yml`.
- `build_apk.py`: one-command local Android build with prerequisite detection, fail-closed Gradle execution and artifact ZIP/SHA-256 verification.
- `tests/`: seven offline unit tests of the build helper, including negative cases.
- `ANDROID_RULES.md`: non-root, visual-asset and validation limits.
- **Status:** no SDK/NDK/Gradle toolchain in current test environment, no APK build or device test. Requires local Android environment.
