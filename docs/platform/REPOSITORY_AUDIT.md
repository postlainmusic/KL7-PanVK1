> Historical inventory: the module counts and ConsoleHost path below describe the earlier Phase 01 snapshot, not the current 2026-12-02 tree. Current source has 15 Android Gradle module directories (14 active including `android-host`, plus suspended `cinema`). `ConsoleHost.java` and its host-owned helpers moved to `modules/android-host`; UI presentation helpers moved to `modules/ui`. See [current architecture](../architecture/CORE_UI_ANDROID_MODULES.md). This migration was committed without running builds or tests at the owner's request.

# GEN01 Phase 01 · Source Inventory / Kiểm kê mã nguồn

Read-only snapshot, 2026-11-30. Git baseline `c9ea9d952b19cd345d0be45e5469bd164d0ffa01` on default branch `postlain-console-v4`. Inventory based on full Git tree API (`truncated=false`).

| Area | Tree entries | Source role |
| --- | ---: | --- |
| Entire repository | 14,086 | Mesa-derived monorepo with POSTLAIN product sources |
| `src/` | 12,354 (11,666 blobs) | Specialized upstream-derived Mesa GPU/C/C++ sources, ~379.7 MB of blob sizes |
| `kl7-gpu-system-app/` | 254 (128 blobs) | Android product, ~717 KB blobs |
| `docs/` | 779 (742 blobs) | Upstream + POSTLAIN docs |
| Android libraries | 14 Gradle modules | Modular Android build, **not** 14 portable library modules |
| Java in Android libraries | 67 files, ~462,921 bytes | Domain + UI/Android-specific code |

## Observed build toolchains

- Android `:app` application ID `com.postlain.kl7gpusystem`; AGP `8.7.3`; Java `17`; compile SDK 35, min SDK 29, target SDK 35; arm64-v8a.
- Modules: artwork, audio, background, boot, cinema, core, data, gpu, home, library, storage, system, ui, updater.
- App CMake C++17 JNI Vulkan diagnostics + Mesa PanVK Meson/Android NDK native components.
- Cloudflare Worker JavaScript/ES module services; GitHub Actions CI.
- No confirmed Windows solution/project, executable, cross-platform UI renderer or universal runtime yet.

## Audit findings

1. **Reusable seed exists:** `LinguaRuntime.java`, `PrismTheme.java`, `PrismRuntime.java` and selected `CorePro*` classes have no Android import and are compiled using independent Java contract tests.
2. **Largest code bottleneck:** `modules/core/.../ConsoleHost.java` is 68,463 bytes in Git, extends `Activity` and mixes focus, diagnostics, navigation, JNI and permissions. Extract with a compatibility layer; do not rewrite in one step.
3. All 14 modules use the `com.android.library` plugin; adding modules did not yield platform-independent build targets.
4. `:modules:core` directly depends on boot/background/audio/ui/storage/updater; feature screens depend on `core`. This direction couples visual host into domain.
5. Media3/VLC/Room/DocumentFile are platform/dependency integration points requiring own contracts.
6. PanVK/Mesa is GPU-specific; Windows has a different driver model and must not import it as mandatory core.
7. Separate cloud Workers are optional backend components, not permission to change the Android executable remotely.

## Source evidence

`kl7-gpu-system-app/settings.gradle.kts`, `app/build.gradle.kts`, `modules/*/build.gradle.kts`, `modules/core/.../ConsoleHost.java`, `ci/verify_core_proplus.py`, `ci/lingua_validate.py`, `.github/workflows/postlain-build.yml`, `docs/core-pro-plus/ARCHITECTURE.md`.

## Completion boundaries

Full transitive dependencies, complete license mapping, accurate Java AST classification, actual phone runtime metrics, cold Gradle build, proprietary asset provenance and Windows host cost are **not** proven by this initial static inventory. The permanent static auditor reports candidates, **not portability certification**.
