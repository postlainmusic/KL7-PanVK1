# GEN01 · Evolutionary Migration Strategy / Kế hoạch chuyển đổi

**Keep same Git repo and Android launcher alive throughout migration.**

## Sequence

1. **Reuse / Giữ** current pure-Java LINGUA, PRISM and CorePro domain contracts with existing unit tests; do not port everything to Rust by fiat.
2. **Extract / Tách** semantic versioned data models, capability contracts, storage abstraction and event types from Gradle Android modules behind shared host-independent interfaces.
3. **Wrap / Bọc** Android Context, Activity, permissions, PackageInstaller, Media3/LibVLC, Room, JNI and GPU HAL in host adapters. Do not change user-facing behavior while extracting.
4. **Test / Kiểm chứng** with a dummy Windows host and independent JVM/FFI tests; choose native ABI/Rust/KMP/UI framework only after measured prototype results.
5. **Replace / Thay** only components that fail portability, performance, security or maintenance benchmarks. Keep existing Android packaging code and backend services.
6. **Consolidate** unified schema, stable compatibility version, regression tests, cross-host build matrix, release provenance and strong signing protections.

## Refactor rule / Nguyên tắc

No giant rename or directory shuffle at outset. A functional vertical slice gets source-level tests, Android backward-compatibility checks, Windows host tests when available and rollback procedure. Keep single `:app` packager and PanVK cache while migration proceeds.

## Semantic/platform split

| Portable contract | Android host implementation | Windows host implementation |
| --- | --- | --- |
| App lifecycle | Activity/ProcessLifecycle | Window/message loop |
| Game discovery | PackageManager + SAF | Filesystem/installed application metadata |
| Media | Media3/LibVLC adapters | Windows media backend |
| Input | Android gamepad/touch | XInput/Raw Input/Windows GameInput where supported |
| Graphics | GLES/Vulkan + optional Mali-specific path | D3D/Vulkan adapter |
| Persistence | Room/SQLite and app-private files | Desktop SQLite/user profile |
| Updates | PackageInstaller + user action | Signed executable/installer and OS policy |
| Localization | Shared catalog schema | Win32/.NET/Qt/other host bridge |

## Rollback & honesty

Commit in small focused units on `postlain-console-v4` only. No force push. Preserve existing Android package ID and data. On a regression, disable new adapter path and restore prior working call sites rather than re-signing a broken commercial APK. Passing CI isn't actual Windows hardware or KL7 user-device acceptance.

## Phase 02 starting point

Move state, schema and lifecycle contracts out of `ConsoleHost` while Android Activity remains the adapter. Formalize capability support and missing-evidence handling. Phase 03 validates the framework and a real EXE, **not Phase 01**.
