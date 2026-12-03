# ADR 0008: Android APK preflight and GLES2 VBO hardening

**Status:** Implemented developer tooling, host-side validation only. Date: 2026-12-03. Product/architecture unchanged.

## Problem

The Android Developer Shell is source-only: its Gradle metadata, CMake and Kotlin Activity have not been built with real Android SDK/NDK or installed on a TECNO KL7. The current execution environment has Java, CMake, Ninja and a host Kotlin compiler but lacks Gradle, Android SDK platform/tooling and NDK. Network access to package providers is unavailable. A reported 6/6 host CTest pass does **not** establish APK success. Previous GLES2 code used client-memory vertex arrays, which should not be relied upon across GLES2 drivers or external bound-buffer state.

## Implemented, narrowly scoped

- Change `platforms/android/adapters/gles2_backend.cpp` to allocate a GLES2 vertex buffer object at program creation, stream each quad through `glBufferSubData`, draw with buffer offsets and restore `GL_ARRAY_BUFFER` binding to zero. Maintain failure handling for shader compilation/link, missing uniforms, buffer allocation and draw errors.
- Add `set(CMAKE_POSITION_INDEPENDENT_CODE ON)` under `if(ANDROID)` before portable static targets, because the Android JNI shared library links these static objects.
- Add `platforms/android/build_apk.py` with deterministic offline preflight for Java/JDK commands, Gradle executable/wrapper, Android SDK Platform 35, SDK build-tools, NDK, CMake, original icon and expected source. It supports `ANDROID_HOME`, `ANDROID_SDK_ROOT`, or local `local.properties`. On a ready workstation the default command actually runs `gradle :app:assembleDebug --stacktrace`.
- Fail closed: remove stale debug APK before running Gradle, check process exit code, verify the produced APK is a ZIP containing `AndroidManifest.xml`, `classes.dex`, `lib/arm64-v8a/libpostlain_android.so`, and the `postlain_icon` PNG, then report actual byte size and SHA-256. The helper does **not** sign a production APK or modify user device data.
- Ignore Android Gradle intermediate directories, locally sensitive SDK paths and APK/AAB artifacts in Git. Add seven unit tests for both positive fixture verification and failure modes. Keep original metallic P unchanged.

## Evidence and limitations

On the available Linux host, the unchanged native Foundation/Controller/Experience/Launcher targets passed **6/6 CTest** after CMake changes. The GLES2 C++ file passed both GCC and Clang `-std=c++20 -Wall -Wextra -Werror -pedantic -fsyntax-only` using temporary GLES2 declarations, **not the Android NDK headers or GPU**. Existing `MainActivity.kt` passed Kotlin 1.9 host compilation with temporary Android API stubs, **not AGP/Kotlin 2.0.21 compilation**. The `build_apk.py` standard-library tests passed **7/7**. Offline dependency guard reported no detected architecture violations within its documented literal-include coverage.

`build_apk.py --check` on the available host correctly blocks build because Gradle and Android SDK/NDK are not installed; the reconstructed working directory also lacks the protected binary icon, whereas GitHub's source tree includes that original icon. No SDK/NDK downloads were made. There was **no** real Gradle invocation, native Android compile, APK, emulator run, device shader output, performance/thermal measurement, GitHub CI, or production signing.

## Next validation gate

Run `python platforms/android/build_apk.py` from a checkout with Android SDK/NDK and Gradle installed, review actual Gradle Kotlin/AGP/CMake diagnostics, verify the APK artifact and icon resource, then physically install and test Android EGL context recreation, GLES2 VBO draw, input and lifecycle on non-root TECNO KL7. If a build error occurs, repair the actual error before claiming an Android APK. Do not add an unapproved GitHub Actions workflow or change the release package ID as a workaround.
