# Android build validation tests

- `test_build_apk.py`: seven offline unit tests for missing SDK/Gradle diagnostics, local.properties discovery, APK ZIP validation, missing native library, and SHA-256 reporting.
- This is **not** a Gradle, emulator, NDK, or device build; its fixture APK is deliberately not a product artifact.
