# POSTLAIN Repository Map

Active deployment: Android KL7; future OS targets exist only as platform-neutral Java 17 contracts. One default branch: `postlain-console-v4`.

| Ownership | Path | Responsibility |
| --- | --- | --- |
| Android application | `kl7-gpu-system-app/app` | APK/manifest/native bridge |
| Android features | `kl7-gpu-system-app/modules` | Core, Home, Cinema, Library, System, GPU, Storage, Updater, etc. |
| Shared foundation | `platform/core`, `platform/experience` | Pure Java contracts, platform-independent state, layout/focus |
| Design | `design-system`, `appicon` | Approved identity and tokens |
| Service backends | `services`, `cloudflare` | Signed OTA, diagnostics, media, lingua |
| CI/developer utilities | `.github/workflows`, `ci`, `tools`, `tests` | Selective jobs, static verification, reporting |
| Diagnostics | `diagnostics/reports` | Sanitized index of GitHub Issues; raw device logs remain private |
| Third-party GPU source | `src`, `include`, `subprojects`, `meson.build` | Upstream Mesa / PanVK dependency |
| Governance/history | `AGENTS.md`, `POSTLAIN_RULES.md`, `docs`, `feedback` | Mandatory rules, acceptance, known issues |

## Dependency direction

```
Android APK → Android features → portable platform core and experience
Library → game runtime contracts → GPU eligibility → independent native driver module
Device diagnostics → authenticated Cloudflare relay → GitHub Issues → public-safe index
Upstream Mesa/PanVK → signed standalone driver (not embedded APK)
```

Module graph must be acyclic, Android-only implementations may not leak into portable Java core, features must not import the app module, and contracts should be stable. Generate an Android module DAG and reverse-impact inventory with `tools/repo_intelligence.py --changed <paths>`; enforce with `ci/verify_repo_structure.py`. The static graph is not Android integration testing. Independent source-quality CI runs when engineering rules or relevant source change, even if APK output is skipped.

## PC retirement and vendor safety

Removed: POSTLAIN `platform/windows-poc`, `platform/windows-installer`, PowerShell PC CI scripts and PC GitHub Actions workflow, Windows-specific test coupling and diagnostics enrollment. Retained: Java 17 portable core/experience and `PlatformIdentity` OS enum for future adapters.

**Do not delete Mesa's own Windows-support fragments inside its third-party source tree**: they are not a POSTLAIN desktop app and deleting them without a complete Meson dependency review risks breaking PanVK. Historical docs may mention retired PC experiments and remain as provenance, not an active build plan.

Large source-directory relocation requires a complete Gradle/Meson/import/CI-path migration and real Android/GPU build evidence. Prioritize source ownership maps, module graph gates and navigation over cosmetic renaming of 12k Mesa source files.


## Kotlin Multiplatform foundation (2026-12-01)

`platform/kmp-core` is a real KMP `commonMain` module consumed by the Android `:modules:core` Gradle dependency. It defines portable schema compatibility and signed-data activation decisions used by native `ConsoleHost` and `PostlainExperienceConfig`. Kotlin/JVM is the **only compiled target**, serving Android. No Windows, macOS, iOS, Linux or JS implementation / CI exists yet. The existing JDK17 platform Java contracts remain for ABI compatibility while migration proceeds. Changes to KMP Core trigger APK rebuild. CI runs `:platform-kmp-core:jvmTest` in the existing APK build. Cloudflare CONTINUUM OTA is unchanged and cannot distribute new executable Core code without an APK.

## 2026-12-02: Android-host extraction

The Android Activity shell `ConsoleHost`, diagnostics/lifecycle coordinator and firmware/store host helpers now live in `kl7-gpu-system-app/modules/android-host`. Status icons, tab transition and signed experience display configuration live in `modules/ui`. The former `modules/core` is a contract/Android-bridge facade over the portable platform foundation; it does not own the Activity. `app` remains the composition root, and FORGE includes fourteen active Android AARs. This is a **source-tree migration, not a verified APK build**.

Home/Library/System now receive the abstract Android UI `FeatureHost` contract from `modules/ui` and have no direct `android-host` Gradle edge. Concrete `ConsoleHost` remains in Android Host and implements the contract. The portable Core is independent; Android UI rendering remains Android-specific. Build and device acceptance are separate gates. See [CORE / UI / ANDROID / MODULES](CORE_UI_ANDROID_MODULES.md).
