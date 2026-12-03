# POSTLAIN LAUNCHER

**Status (2026-12-03):** portable Foundation Core C++20 and Master/Lifecycle plus Capability/Policy/Resource Controllers static libraries are implemented and locally compiled/tested; **no runnable Android APK, Windows application or Launcher executable yet**.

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

No GitHub Actions workflow is added. A no-source report from the guard is expected until Foundation source exists. Command timing is real, but timing a unit test is NOT a Launcher APK/EXE build baseline. Do not upload diagnostic JSON with private argv or paths.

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
