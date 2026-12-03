# ADR 0009: Approved Android APK GitHub Actions workflow

Status: owner approved, 2026-12-03.

The owner approved a **single** Android-only workflow on the repository `main` branch, to enable real APK build/diagnostics without requiring the ChatGPT runtime to carry Android SDK/NDK.

- `.github/workflows/android-build.yml` triggers on push for Android, native Foundation/Controller/Experience/Launcher contracts, APK logo and root CMake; allows manual workflow dispatch. Avoid unrelated docs changes triggering packaging.
- GitHub-hosted Ubuntu 24.04 installs Java 17, Android SDK Platform 35, build tools 35, NDK r27c and CMake 3.22.1. Gradle 8.9 is installed separately and is pinned to the previously documented Android Gradle plugin 8.7.3.
- `platforms/android/build_apk.py` runs a real debug build, rejects stale/invalid APK output and requires AndroidManifest.xml, classes.dex, native arm64 library, and packaged PNG resource. The protected icon source is a preflight requirement.
- Uploads only the verified debug APK as `postlain-android-dev-arm64`, retaining it seven days. No production signing, release deployment, background monitoring, root privilege, game file modifications, or unrelated Windows/driver jobs.
- GitHub job logs, final conclusion, and artifact integrity are the actual CI evidence; a successful push alone is not build proof.
