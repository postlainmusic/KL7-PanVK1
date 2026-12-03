# POSTLAIN | Foundation Core + Core Controllers

**Scope reset on 2026-12-04:** This repository is a native **core-only** engineering baseline. It does **not** contain a Launcher, Android/Windows app, Experience renderer, distribution pipeline, live identity service or APK workflow.

## Actual source

- `foundation/`: standalone portable C++20 `postlain_foundation` with versioned C ABI, memory/config/event/task/service/log mechanisms.
- `controllers/`: independent `postlain_controller` linked to the Foundation public ABI; Master, Lifecycle, Capability, Policy and Resource orchestration.
- `contracts/modules/`: C-compatible declared module metadata and lifecycle callbacks used by Controllers; no feature modules.
- `sdk/cpp/`: header-only C++20 Foundation ABI wrapper; no new library.
- `tests/`, `tools/automation/`: offline regression tests, dependency boundaries and repo governance; **not** shipped application components.

Two native library targets, four native CTest executables. No APK, release or GitHub Actions workflow.

## Host build and tests

Requirements: CMake >=3.21, C++20 compiler and compatible platform threading library.

```sh
cmake -S . -B out/core -DCMAKE_BUILD_TYPE=Debug -DBUILD_TESTING=ON
cmake --build out/core --parallel
ctest --test-dir out/core --output-on-failure
python3 -m unittest discover -s tests/engineering_quality -v
python3 tools/automation/dependency_guard.py --repo . --json
python3 tools/automation/repository_intelligence.py --repo . --all --json
```

Foundation and Controller must compile independently; host test PASS is not Android/Windows hardware verification.

## Rules and protected archives

Before edits read [AGENT_RULES](docs/rules/AGENT_RULES.md), [PROJECT_RULES](docs/rules/PROJECT_RULES.md), and affected component-local rules/PHD maps. Root `PLOG.md` retains historical records.

`assets/`, `feedback/`, `driver_build_only/`, `docs/guides/` and `VISION.md` are **protected user-owned references**, not executable product modules or build dependencies. They are intentionally retained unchanged. The old Launcher/application/workflow source is absent from the working tree but recoverable from Git history; last pre-cleanup commit: `7b9d831871b740e8ac2c9b20d046837917df9ef4`.

The separately deployed official websites, Cloudflare services, existing installed apps and `backup_launcher` are outside this cleanup and are untouched.
