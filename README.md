# POSTLAIN LAUNCHER

**Status (2026-12-03):** portable Foundation Core C++20 and Master/Lifecycle plus Capability/Policy/Resource Controllers static libraries are implemented and locally compiled/tested; **no verified Android APK or Windows application yet**. A real native Launcher static target and unverified Android GLES2 developer shell source now exist. Experience's portable reference core is now locally tested as a separate static target.

| Path | Role |
|---|---|
| [Master Blueprint](docs/MASTER_BLUEPRINT.md) | Versioned product + architecture SSOT: 24 foundations and six approved design groups |
| [Context Index](docs/CHATGPT_CONTEXT_INDEX.md) | Compact AI navigation and current decisions |
| [Agent Rules](docs/rules/AGENT_RULES.md) | Instructions for AI agents working on this repo |
| [Project Rules](docs/rules/PROJECT_RULES.md) | Project-wide requirements and safety boundaries |
| [docs/guides/](docs/guides/) | Preserved design references and historical observations |
| [assets/branding/](assets/branding/) | Original metallic P app icon |
| [assets/design/](assets/design/) | Historical design reference |
| [diagnostics/](diagnostics/) | Sanitized diagnostic metadata |
| [feedback/](feedback/) | Original screenshots and video |
| [driver_build_only/](driver_build_only/) | Isolated KL7 GPU/driver research; no launcher APK dependency |

Before a coding task, agents read the two active rule files. New components will have their own locally named `<COMPONENT_NAME>_RULES.md` only after the component is actually created and its scope agreed. A future `PHD.md` describes each directory's contents and a root `PLOG.md` records completed changes; these are documentation conventions, not extra rule sets.

This repository has real portable Foundation source but **no Android/Windows application source or GitHub Actions build workflow**. Its current research and user assets are retained unchanged. Older deleted content remains available through Git history. Folder separation alone does not establish independent build caching.

**Approved direction (not implemented):** first commercial release targets complete V1 experiences on Android + Windows, with public beta feedback, internally developed official Free/Premium Signature themes, and no Web product. Product features, workflows, assets and packages are not implied by the Foundation implementation.

## Implemented developer tooling (2026-12-03)

The repo includes offline standard-library Python scripts for architecture checks and actual command timing. These are tooling, **not** an app build, production diagnostics or CI.

```sh
python -m unittest discover -s tests/engineering_quality -v
python tools/automation/dependency_guard.py --repo . --json
python tools/diagnostics/build_probe.py --label local-check -- python -m unittest discover -s tests/engineering_quality
```

No GitHub Actions workflow is added. Foundation and Controller C++ sources now exist; the guard scans their literal includes and reports its intentionally limited coverage. Command timing is real, but timing a unit test is NOT a Launcher APK/EXE build baseline. Do not upload diagnostic JSON with private argv or paths.

## Foundation Core C++20 (real native library)

Current minimum build on Linux with CMake >=3.21, C++20 compiler and threading support:

```sh
cmake -S . -B out/foundation-debug -G Ninja -DCMAKE_BUILD_TYPE=Debug
cmake --build out/foundation-debug --parallel
ctest --test-dir out/foundation-debug --output-on-failure
python tools/automation/dependency_guard.py --repo .
```

Native target: `postlain_foundation` (static); ABI: `foundation/abi/postlain_foundation.h`; C++ facade: `sdk/cpp/postlain_foundation.hpp`; local component constraints: `foundation/FOUNDATION_RULES.md` and `sdk/cpp/SDK_CPP_RULES.md`. ABI is **native ABI per OS/toolchain** with version negotiation, not yet validated on Android or Windows.

Local Linux evidence: GCC 14.2 and Clang 17 builds, two CTest executables passed each; GCC ASan/UBSan passed 2/2; dependency guard 0 issues. Sample compile/link timing **only**: 1466.89 ms cold; 15.70 ms no-op on one host. These do not measure APK/EXE packaging. See [ADR 0002](docs/architecture/decisions/0002-foundation-core-first-implementation.md).

## Contracts + Core Controller

The native build also produces `postlain_controller`, a separate static C++20 target linked to Foundation. Public contracts: `contracts/modules/postlain_module.h` and `controllers/master/postlain_controller.h`. The lifecycle planner validates dependency graphs, versions and capability masks before activation. See [ADR 0003](docs/architecture/decisions/0003-module-contracts-master-lifecycle.md).

Existing CMake/CTest commands build both targets. GCC/Clang host builds and GCC sanitizer builds pass 4/4 CTest executables. No feature module, APK or Windows app exists. Controller operations are externally serialized and synchronous callbacks are user-owned; the code is not a dynamic plugin installer or sandbox.

## Implemented Specialist Controllers

The existing `postlain_controller` static C++20 target now contains **Capability** (checks host-provided capability masks), **Policy** (safety > explicit user > adaptive > default), and **Resource** (advisory workload eligibility and foreground/background priority). Lifecycle uses Capability rather than duplicating it. These functions neither detect hardware nor control OS processes, GPU clocks or power state. Explicit keep-background choices are preserved. Real Linux host checks: GCC Debug, Clang Release and GCC ASan/UBSan Debug, each 4/4 CTest PASS; dependency guard: 14 scanned files, 16 recognized include edges, 0 reported issues. No GitHub Actions, Android/Windows builds or device tests. See [ADR 0004](docs/architecture/decisions/0004-specialist-controller-capability-policy-resource.md).

## Repository Intelligence (developer-only)

The existing dependency checker is reused by a new offline developer tool. Default behavior is read-only; `--sync-docs` explicitly writes **only generated inventories** inside existing PHD maps:

```sh
python tools/automation/repository_intelligence.py --repo . --all --json
python tools/automation/repository_intelligence.py --repo . --base HEAD --json
python tools/automation/repository_intelligence.py --repo . --changed-file foundation/abi/postlain_foundation.h --json
python tools/automation/repository_intelligence.py --repo . --changed-file tools/automation/repository_intelligence.py --sync-docs
python -m unittest discover -s tests/engineering_quality -v
```

This performs scoped AI context routing, existing literal-include dependency checks, a conservative version-change signal for three public C ABI contracts, basic filename policy and managed PHD drift checks. ABI binary-layout/consumer compatibility, compiler build graphs, deliverable-specific module versions and packaging speed **are not validated** by it. `.editorconfig` and `.clang-format` configure optional formatter tools, not automated rewrites. No CI workflow, Launcher build or network service is created. See [ADR 0005](docs/architecture/decisions/0005-engineering-intelligence.md).

## Experience Engine: platform-neutral reference core

The native build now includes `postlain_experience`, a **separate** C++20 static library with a versioned C99 `pxe_get_api` function table (`experience/postlain_experience.h`). It implements a real layered draw-command recorder, deterministic software RGBA8 reference output, horizontal gradients, clipped quads, alpha blending, three easing curves, and edge-push focus window math. The drawing-command visitor is intended for future native GPU adapters; **no GPU backend is selected or implemented**.

```sh
cmake -S . -B out/native-debug -G Ninja -DCMAKE_BUILD_TYPE=Debug
cmake --build out/native-debug --parallel
ctest --test-dir out/native-debug --output-on-failure
python tools/automation/dependency_guard.py --repo .
```

Local Linux verification of the exact native source: GCC Debug **5/5**, Clang Release **5/5**, GCC ASan/UBSan **5/5** CTest passed. Guard: **20 source files, 22 recognized include edges, 0 reported issues**. Ninja no-op: no work to do. These figures are **not** an Android/Windows build, frame-rate/visual-quality benchmark, or an APK. The software rasterizer is a correctness baseline only; it is not designed to replace platform GPU renderers. Read [ADR 0006](docs/architecture/decisions/0006-experience-reference-core.md).

## Launcher product and Android developer shell (initial integration)

`postlain_launcher` now compiles as a separate C++20 native target linked to the real Controller and Experience libraries. It owns the actual native Boot/Home/Library/System state and input transitions, edge-push Library focus, a local reduce-motion switch that stops the reference focus highlight pulse, and layer-ordered scene commands. The Library count is caller-provided: no invented installed games, app discovery, third-party launch, system permissions, storage access or persisted settings. The current reference frames are **abstract geometry only**, not approved PS5-level final layout, metallic P boot rendering or a finished user interface.

The Android-specific source under `platforms/android/` contains a GLES2 gradient/alpha quad renderer consuming the sorted Experience command stream, a JNI bridge and a Kotlin landscape `GLSurfaceView` Activity with touch/D-pad/gamepad-A/B mappings. This is source for an **experimental developer APK**, not a verified APK. It does not request HOME role and never touches the original GPU driver project. The original `assets/branding/appicon.png` is copied at build time to Android generated resources without changing the source asset.

**Native host test:**
```sh
cmake -S . -B out/native-debug -G Ninja -DCMAKE_BUILD_TYPE=Debug
cmake --build out/native-debug --parallel
ctest --test-dir out/native-debug --output-on-failure
python tools/automation/dependency_guard.py --repo .
```

**Android developer build** (requires local Android SDK platform 35, NDK, CMake, JDK 17 and Gradle 8.9; no Gradle wrapper is currently checked in):
```sh
cd platforms/android
gradle :app:assembleDebug
```

Gradle metadata pins Android Gradle Plugin 8.7.3 and Kotlin plugin 2.0.21; the test application ID is `com.postlain.launcher.dev`, arm64-v8a only. No signing/distribution/release pipeline is configured. Local Linux verification on exact new native source: GCC Debug **6/6**, Clang Release **6/6**, GCC AddressSanitizer/UndefinedBehaviorSanitizer **6/6** CTest PASS; JNI and GLES2 C++ syntax validation with local GL declaration stubs plus JDK JNI headers PASS (this is **not** NDK compilation). Dependency Guard: 26 source files, 28 recognized C++ includes and 0 detected violations within its scope. No Android Kotlin/Gradle APK compilation, GPU/device validation, visual quality or frame-rate claims. Read [ADR 0007](docs/architecture/decisions/0007-launcher-native-android-developer-shell.md).

## Android build hardening (2026-12-03)

The Android GLES2 adapter now streams quad vertices through an OpenGL ES 2.0 VBO, avoiding implicit client-memory vertex arrays and stale GL_ARRAY_BUFFER assumptions. Android shared JNI now requests position-independent native static objects. Generated APK/AAB outputs, Gradle caches and private `local.properties` are ignored by Git.

Use a single **local** command from the repository root once Android SDK Platform 35, SDK build-tools, NDK, CMake, JDK 17+ and Gradle 8.9 are installed:

```sh
python platforms/android/build_apk.py --check
python platforms/android/build_apk.py
```

The helper checks prerequisites, runs real `:app:assembleDebug`, rejects a missing/broken APK or one without arm64 `libpostlain_android.so`, `classes.dex`, manifest or branded icon resource, and emits the APK's actual SHA-256. `--json` provides a local machine-readable report. It **cannot download/install the Android SDK or sign a production build**.

**Verification completed:** 7/7 offline Python build-helper unit tests, existing 6/6 native CTest, GCC/Clang -Werror GLES2 host syntax using declaration stubs, and Kotlin 1.9 host syntax compilation against temporary API stubs. The actual Android SDK/NDK/Gradle is absent from this runtime and network download unavailable, so **no Gradle/NDK/Android APK build, GitHub CI, install or TECNO KL7 device validation was run**. See [ADR 0008](docs/architecture/decisions/0008-android-build-preflight-gles2-vbo.md).

## Android APK CI

The owner approved the single `.github/workflows/android-build.yml` workflow. Relevant pushes to `main` trigger a real Android debug APK build in GitHub Actions; the Actions page shows job status and the `postlain-android-dev-arm64` artifact only after successful APK integrity checks. Workflow is Android-only, not a release or a device test.

## Phase 1 native identity contract

Independent `services/identity/` C++20 library with C99 ABI evaluates externally signed leases for Free 7d, Plus 15d, Pro 30d, Elite 60d, Lifetime 365d. CTest covers boundaries. Signature verification is injected and mandatory, but no production verifier, POSTLAIN account, registered device service or Android UI integration exists yet. See ADR 0010.

## Phase 1 release manifests

The existing Android workflow runs offline distribution tests. Opt-in preview publishing renames the verified artifact to `postlain-android-dev-arm64.apk`, generates a SHA-256 byte-checked `postlain-release.json` (debug-only), and uploads both as GitHub Release assets. A separate dry-run R2 retention planner models max 12 versions/platform with two stable releases protected when available. Neither the planner nor workflow deploys to Cloudflare, grants stable approval or signs production APKs.

## Phase 1 distribution refresh (2026-12-03; supersedes previous opt-in description)
The existing Android workflow now automatically attempts to publish the **newest verified debug-signed APK** after a successful build. The publisher checks latest main, generates an integrity-checked manifest, and uses GitHub Actions OIDC (without stored GitHub or Cloudflare upload secrets) to submit the bytes to an authenticated Cloudflare Pages Function. A server-side checksum check stores immutable R2 artifacts and updates a public latest pointer. `postlain.com` and `launcher.postlain.com` are Cloudflare Pages custom domains; downloads use `downloads.postlain.com`. A workflow trigger, source commit or Pages deployment is NOT proof that publication or real device testing succeeded. Consult the actual Action publish job and R2 inventory; do not call any preview Stable. The 12-version/two-Stable retention plan is deferred until Commercial mode. All current ecosystem policy is in the shared blueprint.
