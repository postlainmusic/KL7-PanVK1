# POSTLAIN CORE → UI | ANDROID → MODULES

Status: **FEATURE HOST CONTRACT SOURCE IMPLEMENTED; CI / APK / KL7 DEVICE TESTS PENDING** (2026-12-02).

## Ownership
| Layer | Path / Gradle unit | Responsibility |
|---|---|---|
| Portable Core | `platform/kmp-core`, `platform/core`, `platform/experience` | Shared contracts, policies, state and portable experience values; no Android Activities |
| Android contract facade | `:modules:core` | Stable `CoreFeaturePort`, logger and Android-bound platform/lingua bridges; no feature project dependency |
| UI + Android feature host contract | `:modules:ui` | Visual transitions, status indicators, signed experience display configuration, abstract `FeatureHost` Activity capability contract |
| Android host | `:modules:android-host` | `ConsoleHost`, Activity lifecycle, permission/diagnostic handling, firmware/store coordination |
| Feature modules | `:modules:home`, `:modules:library`, `:modules:system`, etc. | Independently compiled feature code and assets |
| APK composition | `:app` | `MainActivity`, `AppFeaturePort` and dependency wiring |
| CI assembly | POSTLAIN FORGE | Source-keyed AARs and verified Maven binary APK assembly |

## Current dependency rules

1. Portable Core must never import Android classes.
2. `:modules:core` must not compile against any feature or `:modules:ui` or `:modules:android-host`.
3. UI must not compile against Android-host.
4. Android-host may consume Core contracts and UI, but not individual feature implementations; app supplies the feature adapter through `CoreFeaturePort`.
5. App composes the fourteen active module AARs. CINEMA remains `SUSPENDED` and absent from both Gradle inclusion and binary APK dependencies.
6. Android `ConsoleHost` retains the original Java package and JNI symbols, so native library entry points are unchanged.

## Deliberate migration boundary

Home/Library/System (including Game Hub, artwork and runtime helpers) now compile against `FeatureHost` in `:modules:ui`, not concrete `ConsoleHost` in `:modules:android-host`. The latter implements the contract using existing state and exposes diagnostics and capability probes through typed façade methods. The feature Gradle modules no longer depend on `android-host`. This is an **Android UI contract boundary**, not platform-neutral rendering: the abstract contract still extends Android `Activity`. Full cross-OS presentation requires separate platform adapters/renderers. CI, APK, and physical KL7 verification remain separate evidence gates.

## Source migration

- Activity and Android-specific helpers: `modules/core` → `modules/android-host`.
- UI display helpers and experience layout model: `modules/core` → `modules/ui`.
- Gradle app and binary Maven catalog still include `android-host`; Home/Library/System now depend on `ui` and never directly on `android-host`.
- Source-path checks, topology documentation and active AAR count were updated together.
- This change requires Android feature module compilation and binary-only APK verification before treating the refactor as built. Do not infer device behavior from static checks.

## Kotlin commonMain feature logic migration (source staged; verification pending)

`PortableConsoleLogic.kt` owns deterministic Home selection restore, Library
search/recent ordering and System category/title/profile policies. Android Home,
Library and System now adapt package-manager labels, last-played preferences and
localized UI state into portable inputs, retaining their Android views, controller
focus, persistence, permissions, native rendering and SAF entry points.

Java feature sources remain Android presentation/adapter code; this is neither a
Kotlin rewrite of those Android views nor proof of iOS/macOS/Windows readiness.
The Java ABI, initial focused-game preference, stable recent ordering and original
case-insensitive search semantics remain required. Confirm compilation, JVM/Linux
KMP tests and Android feature integration before any release or device acceptance.

### Portable policy ownership (additional migration)

The universal lifecycle effect plan, Core contract validation, port result validation,
state payload equality and Lingua locale selection/revision now belong to Kotlin
`commonMain`. JVM/Android Java APIs remain binary-compatible adapters and own
platform-specific MessageFormat/BCP47 parsing, cryptography, filesystem I/O,
listener dispatch and Android lifecycle. These intentionally platform-bound
adapters are not evidence that all POSTLAIN code is Kotlin or that non-Android
application renderers are implemented. Test evidence and device acceptance are
tracked separately.
