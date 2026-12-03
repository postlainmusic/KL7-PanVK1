# ADR 0007: Native Launcher model + Android GLES2 developer shell

Status: initial implementation and Linux host integration tests; Android APK/NDK and device verification pending. Date: 2026-12-03. PAMA architecture unchanged.

## Purpose

Integrate the existing Foundation, Master Controller, and Experience Engine with the first **real product consumer** before choosing a production graphics stack. The initial Android-specific implementation is a narrow GLES2 developer harness. No approval is implied for unfinished final visual identity, navigation changes, future game launching, or privileged system hooks.

## Technical implementation

- `products/launcher/`: one independently compiled C++20 `postlain_launcher` static library, linked to `postlain_controller` and `postlain_experience`. Version-negotiated C99 `pll_api_v1` exposes lifecycle, tick, input, library count, read-only snapshot and drawing into a caller-owned Experience frame.
- Master Controller activates one real `launcher.session` module, registering a borrowed Launcher instance through Foundation's service registry and unregistering on orderly shutdown. Boot is a timed state before Home. Home/Library/System are views within the product, **not** fake independently running modules.
- The app's in-memory state includes focus and edge-push Library window, in-app preview, and a session-only reduce-motion switch that suppresses the animated focus highlight. The Library item count is supplied by caller; there is **no app/game scanning or external launching**. The current scenes emit abstract gradients/quads, with no text, fonts, poster decoding, original P image boot animation or final interaction fidelity.
- `platforms/android/adapters/`: JNI entrypoints and an OpenGL ES 2.0 renderer that consumes Experience's sorted draw-command stream and draws shaded quads into an existing Android `GLSurfaceView` GL context. Touch and D-pad/gamepad key events are queued to that GL thread to avoid concurrent access to non-thread-safe native state. No root, special privileges or GPU driver override.
- `platforms/android/app/`: Kotlin landscape developer Activity with minimal input navigation, native render loop and lifecycle hooks. Android developer package uses `com.postlain.launcher.dev`, not the prior installed product ID. Build-time resource copy reuses `assets/branding/appicon.png` without touching the original. There is no HOME intent, library scanner, user-data access or distribution/signed release pipeline.
- JNI and platform native library are compiled only under `if(ANDROID)`. Portable Launcher stays a separate target and does not link against Android code.

## Build behavior and proof

The exact native Launcher source and C consumer tests compile with CMake Ninja and pass **6/6 CTest** on Linux GCC Debug, Clang Release, and GCC AddressSanitizer/UndefinedBehaviorSanitizer. Host checks exercise Master-backed startup, ABI negotiation, boot timing, library window/focus, preview/back, system preference, animated-vs-reduced-motion focus commands, frame drawing and RGBA memory. Build no-op reports `ninja: no work to do`.

For the Android GLES2 and JNI translation units, Linux GCC and Clang host **syntax only** checked using local GLES2 declaration stubs and JDK JNI headers. This proves neither actual Android NDK compilation nor GPU rendering on a phone. The offline include guard reports 26 source files scanned, 28 recognized edges, 0 reported issues; it is not a complete Gradle/CMake graph validator.

No Android SDK/NDK/Gradle installation was available in the test runtime. Therefore no Android Kotlin compilation, Gradle sync, APK, device test, screenshot, GPU performance, 4K, FPS, battery or thermal measurement can honestly be claimed. GitHub CI was not created or run under existing repo restrictions. The Windows platform adapter and actual PlayStation-grade visual identity remain unimplemented.

## Integration and next verification gates

1. Build `platforms/android` with Android SDK API 35 + NDK + JDK17 + Gradle 8.9, then resolve actual Gradle/Kotlin/NDK compiler errors and inspect generated app/icon. Gradle metadata uses AGP 8.7.3 and Kotlin 2.0.21; no Gradle wrapper is checked in.
2. Verify GLES2 context loss/recreation, RGBA blending, touch/gamepad mapping and Activity destruction on TECNO KL7 non-root, then compare to reference buffer visually.
3. Add real icon/art decoding, design-system typography, persistent settings and lawful installed-app Library only after explicit data/API contracts. Restore user focus and preserve independent background work.
4. Confirm Android-first native GPU backend and native shell UX against accepted art-direction quality gates before declaring any feature or Android APK complete.

This ADR is technical implementation evidence, **not** authorization to replace the original branding or present the developer shell as a finished Launcher.
