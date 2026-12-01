# POSTLAIN CORE → UI | ANDROID → MODULES

Status: **SOURCE IMPLEMENTED; NOT BUILT OR TESTED** (owner-directed, 2026-12-02).

## Ownership
| Layer | Path / Gradle unit | Responsibility |
|---|---|---|
| Portable Core | `platform/kmp-core`, `platform/core`, `platform/experience` | Shared contracts, policies, state and portable experience values; no Android Activities |
| Android contract facade | `:modules:core` | Stable `CoreFeaturePort`, logger and Android-bound platform/lingua bridges; no feature project dependency |
| UI | `:modules:ui` | Visual transitions, status indicators, signed experience display configuration |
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

Home/Library/System still compile against the concrete `ConsoleHost` API. That is an **incomplete layer inversion**, even though source ownership and the Core-to-feature direction are separated. The follow-up architectural milestone is to publish a stable view/runtime host contract and make feature modules depend on contracts instead of `:modules:android-host`. This work must not be represented as complete portability.

## Source migration

- Activity and Android-specific helpers: `modules/core` → `modules/android-host`.
- UI display helpers and experience layout model: `modules/core` → `modules/ui`.
- Gradle source dependencies and the binary Maven catalog include `android-host`.
- Source-path checks, topology documentation and active AAR count were updated together.
- No builds, automated tests, CI reruns, APK generation, device tests or release were invoked in this migration. A source-only commit intentionally uses `[skip ci]` to avoid triggering the normal push validation.
