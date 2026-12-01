# POSTLAIN Modular Platform · implementation and verification record

**Target:** `postlain-console-v4` (single development branch). **Channel:** Android developer.  
**Scope:** APK Core + independent signed module packages, not an assertion of GTA V gameplay compatibility.

## Implemented in GitHub and Cloudflare

| Area | Source of truth | Verified result |
|---|---|---|
| APK selective build | `.github/workflows/postlain-build.yml`, `ci/modular/detect_changes.py` | Android-only run 46618360464: APK success; GPU, analyzer and module publication skipped |
| APK without PanVK | Android workflow and `ci/apk_inventory.py` | Run 46618360464 passed the explicit ZIP exclusion gate |
| Separate native driver | `ci/modular/package_module.py` and `.github/actions/postlain-panvk/action.yml` | Run 46619342466: GPU module build success |
| Analyzer rules module | `ci/modular/analyzer_rules.json` and analyzer Java | Run 46619342466: analyzer build success |
| English, Vietnamese and theme packs | Android `lingua/*.json`, `ci/modular/theme_postlain.json` | Run 46619342466: resources job success |
| Immutable Cloudflare delivery | `services/continuum-worker/src/index.js` and R2 binding `RELEASES` | R2 signed-catalog source generation 3 contains five module entries `1.0.354` |
| Android module manager | `PostlainModuleManager.java` | Compiles in development APK; no physical KL7 acceptance yet |
| Shared storage migration | `PostlainStorage.java` | Source and CI contract; destructive migration on actual device **not yet accepted** |
| Android periodic background check | `PostlainModuleBackgroundJob.java` | Uses JobScheduler with 15-minute minimum; actual scheduling device telemetry pending |
| Grouped persistent popup | `PostlainUpdateNotice.java` and `PostlainUpdateRecovery.java` | Compiles; physical controller and restart acceptance pending |
| PC build policy | `.github/workflows/postlain-build.yml` and `.github/workflows/postlain-gpu-driver.yml` | First-party Windows workflow retired; Android and GPU are the only active pipelines |

## Foundation Rebuild 2.0 evidence checkpoint

- [Run 46646818482](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46646818482) passed the independent quality job, APK, and module jobs for commit `4aa3f8e`.
- [Run 46647592339](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46647592339) passed APK and source gates for commit `c87d872`; unrelated module builds correctly skipped.
- The Android Module Manager now stores and revalidates activated payload SHA-256 for data access and driver directory eligibility. Modules installed with older metadata lacking `payloadSha256` require repair or re-download; device recovery remains unqualified.
- Room database v1 schema export and real-frame P99 were integrated. Source build PASS is not migration or performance acceptance.
- Public diagnostic issue index schema 2 is metadata only and never asserts KL7 verification.

## On-device storage contract

```
/storage/emulated/0/POSTLAIN_LAUNCHER/
├── Games/                       # ABSOLUTELY PROTECTED
└── launcherdata/
    ├── Analyzer/  Artwork/  Backups/  Cache/  Cinema/
    ├── Config/  Drivers/  Languages/  Logs/  Manifests/
    ├── Media/  Mods/  Modules/  Music/  Profiles/
    └── Runtimes/  Saves/  Screenshots/  Themes/  Updates/
```

The first storage-schema-v2 migration deletes legacy public root entries and resets `launcherdata`; `Games/` is excluded and path guards reject traversal and symbolic-link deletion. This is **destructive by explicit user decision** and must be tested on a disposable device/data fixture before broad rollout. APK-private preferences and application data are not cleared by this migration.

The release format retains **only one activated version per module ID** on the device. A staging copy may coexist during download/verification. Versioned `.pkg` files under `launcherdata` are mirrored publication artifacts; trusted payloads reside in protected app-private storage. Android library loading from app-private storage is not the same as driver gameplay compatibility.

## Module transport and security

- Cloudflare: `/v3/android/developer/modules/manifest`, `/signal`, immutable object URLs and authenticated `PUT /publish`.
- GitHub OIDC is required for publication; no long-lived Cloudflare publish token is committed.
- The signed manifest is ES256, validated before parsing; payload checks include SHA-256, ZIP entry allow-list, bounds, device ABI, Android SDK and ELF AArch64 header.
- Development signing presently reuses the existing firmware signing identity when a dedicated module signing binding is absent. This is **not a production key-rotation strategy**.
- Installed package metadata includes a generation counter for rollback prevention.
- Update notifications persist until explicit Close and can combine multiple updated modules.
- Wi-Fi-only policy applies to independent modules and Core OTA checks; Android remains in control of connectivity and process restrictions.

## Not yet validated or not yet implemented

1. **Physical TECNO KL7 acceptance**: first install, signature validation, R2 download, migration, module activation, PanVK `dlopen`/Vulkan scene, and gameplay evidence are pending. CI cannot substitute for these.
2. **Native runtime and optional Cinema backend extraction**: Android shell, media engine dependencies and existing game-process integration remain in the APK while ABI-safe backend isolation is incomplete. No claim of independent GTA V engine or LibVLC hot-swapping.
3. **True WebSocket push via Durable Objects**: V3 includes a signed manifest and lightweight signal endpoint, but foreground currently uses periodic checks; Android background uses scheduled work. Cloudflare Durable Object binding and end-to-end WebSocket wakeup are not deployed.
4. **Hard runtime health checks/late-failure rollback**: install verifies package and structural compatibility, but PANVK render/gameplay qualification must be completed before trusting a new driver for gameplay. Stock Vulkan fallback remains necessary.
5. **Public-production release**: the repository's development APK signing key is publicly exposed; signing identity migration, third-party licensing and privacy review remain blockers.
6. **Persistent native process relaunch**: Android non-root forbids promising unconditional automatic foreground relaunch after APK replacement.

## Exact acceptance matrix required before calling the platform complete

- First launch preserves bytes of every file in `Games/`, removes only authorized legacy data, creates a single `launcherdata/`, and does not repeat migration on next update.
- Install all five compatible modules via signed V3 manifest; test checksum corruption, wrong device, wrong ELF, timeout, network interruption, low storage, and process termination during update.
- Launch native driver probe and verify **actual** Vulkan graphics, not merely download and `dlopen`; fall back safely to stock driver.
- Confirm background download defers activation while a game/video/PiP session is active; foreground and network policy tests must distinguish Android limits.
- Verify popup shows the factual changelog and persists across app restart; only Close dismisses it, including a manually installed replacement APK.
- Commit a module-only source change, verify APK job is **skipped**, module job runs, R2 catalog advances, and the device receives it without reinstalling the APK.
- Confirm module cleanup keeps one active version ID and retains no obsolete package after successful activation.
- Confirm GitHub diagnostics and R2 records identify exact module ID, version, run number and device-side failure reason.

The GitHub Actions success states are build/distribution evidence only. Do not mark the on-device rows as passed without signed telemetry and physical test.

## Experience build isolation: 2026-12-01

**Implemented in source:** `experience-postlain` is a signed V3 data module with a dedicated FORGE Android job. Only its validated `ci/modular/experience_postlain.json` input can change without rebuilding Android APK, provided an eligible published baseline exists. Native Android/Core/renderer changes still require APK packaging. The Android `ConsoleHost` reads the verified module through `PostlainModuleManager.dataModule` and applies bounded navigation and HOME geometry, falling back to bundled tokens if data is unavailable or incompatible. No executable UI code is downloaded.

**Cloudflare distribution evidence:** GitHub Actions run [46661369090](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46661369090) reported a successfully verified `experience-postlain 1.0.381` upload and a signed CONTINUUM catalog generation **12** in R2. That same run's APK job failed a now-updated legacy UI contract check; module delivery success does **not** prove new APK or installed-device compatibility.

**Remaining acceptance:** full declarative UI conversion beyond HOME geometry/navigation, proof of APK-skipped UI-only changes in an actual eligible CI run, successful APK compile and distribution of the native consumer, KL7 visual/gamepad hot reload, rollback qualification and repeatable cold/warm build time comparisons. None of these can be marked ACCEPTED from module publication alone.

**Independent UI-only release verification:** [Android run 46662549474](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46662549474), commit `51d8395`, changed the native navigation underline configuration from 38 to 40 via `experience_postlain.json`. Source quality and Experience package jobs passed, while **APK, GPU, Theme, Analyzer and Lingua jobs were skipped**. Experience package build job took 13 seconds (excluding dependent quality, queue and publication). CONTINUUM R2 reported `experience-postlain 1.0.384`, signed manifest generation **13**, publication PASS. This proves the declared code-independent build and signed distribution path, not on-device KL7 activation or the full native UI extraction.

## Four-surface Experience layout build verification (2026-12-01)

**Implemented and APK BUILT:** Existing signed `experience-postlain` layout envelope now includes bounded `navigation`, `home`, `library`, `system`, and `cinema` sections. Native Android screen renderers consume each section while retaining executable code, media player, permissions and controller integration in the APK. Android workflow [46666012631](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46666012631) succeeded, including APK verification and OTA publish, commit `f9202221`. This is **independent layout data**, not independent downloadable Android executable surfaces or a full declarative view interpreter.

**UI-only change proved:** A LIBRARY filter spacing change in `ci/modular/experience_postlain.json` was committed as `d5d1a916`; [run 46666765817](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46666765817) passed quality and the separate Experience job, **skipped APK**, and published signed `experience-postlain 1.0.398` with CONTINUUM generation **15**. No new Cloudflare Worker, signing identity or workflow was created.

**Unverified:** device-side live layout activation, focus/scroll preservation during every UI reload, appearance quality, full screen migrations, per-screen independent artifact IDs, and 60-second full APK goal. Binary changes still require an APK update. Keep physical TECNO KL7 tests as separate acceptance and do not mark the entire EXPERIENCE or modular build initiative complete.

## Android AAR compilation and APK assembly DAG (implementation in source)

The existing Android workflow now declares a separate `android-aars` job that produces one debug AAR for each of the 14 Gradle Android library modules, independently of APK compilation and in parallel with the Core Quality Gate. `ci/forge/android_aar_catalog.py` computes transitive source fingerprints from the tracked Gradle/module/platform dependency graph, validates AAR ZIP structure and publishes checksums and dependency metadata. The APK job verifies the identical source closure and artifact checksums before assembly. A source-keyed Gradle compiler/output cache is shared between both jobs and across eligible runs. The assembly-assets shader/icon job remains separate.

**Current binary boundary:** The APK still resolves local Gradle Android projects so Android resources, code generation, native libraries and transitive dependencies retain their supported variant-aware semantics. Verified AARs are build evidence and cache producers, **not** yet substituted as external Maven dependencies; passing the artifact integrity gate alone does not demonstrate a binary-only APK assembly. Core still directly references Android feature libraries. Independent AAR publication with complete Gradle Module Metadata/POM, binary variant substitution, removal of Core-to-feature dependencies and incremental performance/device acceptance remain outstanding.

**Evidence state:** IMPLEMENTED in source. CI build/test/physical KL7 results must be recorded separately from the initial commit; no claim of end-to-end acceptance, stable production signing or dynamic executable-module updates.

## FORGE lifecycle control: Cinema SUSPENDED (owner decision supersedes frozen AAR)

The prior Cinema binary-lock strategy and run #430 artifact-restore failure are historical. The owner's updated decision is to leave Cinema UI-only until development resumes, **not** to ship or reuse the historical Cinema AAR.

The lifecycle source of truth is `ci/forge/module_lifecycle.json`. Supported states are `ACTIVE`, `FROZEN` and `SUSPENDED`. `ACTIVE` remains the default for the 13 working Android libraries. `SUSPENDED` completely removes Cinema from Gradle settings, APK project dependencies, AAR catalog, source compilation, Media3/LibVLC runtime dependencies and Cinema-specific CI checks. The Cinema sources stay untouched in `modules/cinema`, ready for explicit reactivation. `FROZEN` is reserved and rejected until a secure metadata-complete binary-resolution strategy is implemented.

The user-facing `CINEMA` tab stays in the persistent launcher shell; `MainActivity` displays the localized `CinemaAvailability.message` development placeholder. All Cinema engine/player/media-picker methods are inert while suspended; navigation/controller handling remains in the shell.

FORGE `android_aar_catalog.py` fingerprints active source closures and reuses verified unchanged AARs from previous successful catalogs when available. An inaccessible or expired historical artifact now means only a cache miss and rebuilding **active modules**. It must never trigger a Cinema build. The catalog must contain **exactly 13 active modules, no Cinema**. APK assembly still uses Gradle project dependencies for active Android libraries; independent binary-only assembly remains a separate engineering milestone.

**Evidence state:** IMPLEMENTED as source-level workflow/Gradle/lifecycle changes. Automated run and APK build must be verified on the new commit; physical TECNO KL7 acceptance is still NOT RUN. The previous run #430 was blocked by the superseded Cinema artifact retrieval gate.

## FORGE Core reuse and binary-only APK assembly, source implementation

**Cross-run portable Core JVM:** The Android quality job restores the JVM JAR, portable runtime classpath and SHA-256 manifest using a content-addressed key covering Kotlin sources, Gradle toolchain input and the relevant test suite. Exact verified cache hits skip Kotlin JVM/Linux compilation; source quality checks still execute. Cache misses build/test and save the verified bundle, preserving the same-run artifact handed to the APK. The independent Android AAR job can consume this cached portable JVM JAR too.

**Core-to-feature direction:** Android Core now defines `CoreFeaturePort` and the APK implements `AppFeaturePort`. The old `ConsoleHost` concrete dependencies on Boot, Background, Audio, Storage, Updater and UI are injected by the APK at runtime rather than linked into Core's Gradle project. `:modules:core` declares **no** `project(":modules:...")` dependencies. Logger, tab transition, and Lingua pack signature verification were rehomed into the Core module because they are common shell contracts. Optional module catalog access is inverted through `CoreModuleCatalog.Provider`, implemented by the APK; Storage/Updater depend inward on Core. This is an implementation milestone awaiting qualified APK and on-device use, not a claim of stable ABI/API compatibility acceptance.

**Binary-only APK assembly:** FORGE's AAR producer now also stages the three platform Java/KMP JARs and converts the 13 verified Android AARs and three JARs into an ephemeral source-fingerprinted, checksum-checked local Maven repository. Generated POM files describe direct compile/runtime module and third-party dependencies. The APK's CI Gradle invocation passes `POSTLAIN_FORGE_MAVEN_REPO` and `POSTLAIN_FORGE_COORDINATES`, and resolves the 13 Android binary coordinates, not `project(":modules:...")`. A CI guard fails if the APK Gradle output contains source-module task execution. Existing local IDE project-source builds remain supported. No code or artifact for Cinema is included; it stays `SUSPENDED`.

**Qualification still required:** The first new CI run must prove Gradle's Maven POM/AAR transitive resource and dependency resolution, APK class and resource linkage, checksum, signing, and unchanged runtime behavior. The Maven repository is a **CI assembly artifact**, not an Android runtime plugin loader or signed module update. Platform JVM JAR packaging remains a producer build step; independent per-platform JAR cache reuse and real device acceptance remain outstanding. Physical TECNO KL7 acceptance is still NOT RUN. Do not claim the complete Core extraction is 100%.

**December 2 Core inversion follow-up:** Historical Android run #434 built the 13 AARs but was blocked before APK compilation by a legacy static audit that counted the preserved, SUSPENDED Cinema source as an included module. That audit is now lifecycle-aware. The Maven POM generator also leaves third-party dependency types to the upstream POM, avoiding forcing external AARs into JARs. The new Core port and app adapter require fresh CI compilation and binary APK qualification before acceptance. No Cinema source or binary was reactivated.
