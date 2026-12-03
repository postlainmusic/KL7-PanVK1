# Repository map

**Current state:** portable Foundation, Controllers, Experience Engine and native Launcher are implemented and tested in GitHub CI. The Android Developer Preview has produced verified debug APK artifacts; active Android UX now uses the original backup View composition over an isolated HandlerThread/JNI Controller state bridge. Physical-device acceptance, production signing and Windows shell are not complete.

- [Master Blueprint](docs/MASTER_BLUEPRINT.md): authoritative product and technical constraints (chapters 1–30).
- [Repository Architecture](docs/REPOSITORY_ARCHITECTURE.md): the one PAMA ownership tree, dependency/ABI boundaries, build, quality and roadmap strategy.
- [Project Rules](docs/rules/PROJECT_RULES.md) and [Agent Rules](docs/rules/AGENT_RULES.md): two project-wide rule sets.
- `assets/`, `diagnostics/`, `feedback/`, `driver_build_only/`: existing data/branding/research; GPU driver never links into Launcher.
- `PLOG.md`: completed tasks and evidence.

**Not yet accepted:** physical KL7 visual/input/performance evidence, stable signing and in-place upgrade proof, native POSTLAIN ID integration, final Launcher UX and Windows shell. Do not create placeholder components or invent completed product capabilities.

## Implemented engineering directories

- `tools/automation/`: offline dependency guard plus repository intelligence (context routing, ABI/version signals, opt-in PHD inventory and naming checks).
- `tools/diagnostics/`: local command duration/error probe and local map/rules.
- `tests/engineering_quality/`: six baseline tooling tests and seven repository-governance tests, local map/rules.
- `docs/architecture/decisions/`: ADRs 0001–0005 for engineering design and evidence. No app source or CI yet.

## Implemented native code

- `CMakeLists.txt`: real CMake/CTest Foundation + Controller native build entry.
- `foundation/`: single static C++20 native target, C ABI header, actual mechanisms, C/C++ tests, local maps/rules.
- `sdk/cpp/`: C++20 header-only Foundation facade and local map/rules.
- `docs/architecture/decisions/0002-foundation-core-first-implementation.md`: ABI/ownership, current limits, build evidence and next gate.

## Implemented contracts and orchestration

- `contracts/modules/`: real C99 descriptor, version/dependency/capability contract and local rules/map.
- `controllers/master/`: actual Master Controller C ABI, lifecycle orchestration and C integration tests.
- `controllers/lifecycle/`: deterministic DAG, version and capability planning.
- `controllers/CMakeLists.txt`: one controller static target linked to Foundation.

- `controllers/capability/`, `controllers/policy/`, `controllers/resource/`: real specialist decisions in the existing Controller target, local PHD/rules.
- `controllers/tests/`: C client specialist integration test.

## Engineering governance (local tooling)

- `.editorconfig`, `.clang-format`: formatting conventions only; no bulk formatting without an installed and explicitly executed tool.
- `tools/automation/repository_intelligence.py`: opt-in/changed-file local check with JSON report. Does not build, start CI, alter user data or rewrite PHD prose; only `--sync-docs` updates managed generated inventories.

## Experience Engine

- `experience/`: real independently compiled `postlain_experience` C++20 static target, C ABI, platform-neutral layered commands, CPU reference renderer, easing, focus, C integration test and local PHD/rules.
- `experience/rendering/`: reference RGBA8 clip/gradient/alpha and ordered draw-command visitor. Not the final GPU backend.
- `experience/motion/`, `experience/interaction/`: working easing and edge-push focus primitives; no completed Launcher UX.

## Implemented first product/platform integration

- `products/launcher/`: native C++20 Launcher library, versioned C ABI, Boot/Home/Library/System model, Master integration, Experience reference scenes and C integration test.
- `platforms/android/`: active View Android developer console, serialized JNI native Launcher state and separate inactive GLES2 reference backend; debug APKs have been CI-verified, device acceptance remains open.
- `docs/architecture/decisions/0007-launcher-native-android-developer-shell.md`: scope, real tests and Android limits.

## Android build validation

- `platforms/android/build_apk.py`: local build preflight, real Gradle debug invocation and fail-closed APK structure/hash verification.
- `platforms/android/tests/`: offline build helper unit tests and local component rules.
- `platforms/android/adapters/gles2_backend.cpp`: GLES2 VBO streaming code replaces client-side pointers.
- `docs/architecture/decisions/0008-android-build-preflight-gles2-vbo.md`: engineering evidence and missing platform-toolchain blocker.

## Approved Android CI
- `.github/workflows/android-build.yml`: approved Android-only workflow now checks repository intelligence and Android preflight tests before native CTest, Gradle APK validation and verified preview publication. Actual run evidence in GitHub Actions.

- `services/identity/`: native offline lease policy, not connected to app login yet.

- `distribution/`: deterministic developer release manifests/retention checks, with live OIDC-backed publication to the already configured Cloudflare R2 development preview.
