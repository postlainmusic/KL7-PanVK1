# POSTLAIN | Foundation Core + Core Controllers

**Scope: core only (2026-12-04).** This repository does not ship Launcher, Experience, APK, EXE, identity service, distribution or GitHub Actions workflow.

## Source

- `postlain_foundation`: single portable C++20 static native library with version-negotiated C99 ABI. ABI 1.1 preserves the entire v1.0 table prefix and returns a legacy-sized table when requested with minor=0. It appends observable tracked tasks (status, pending-only cancellation, wait/release), publisher-side typed-event schema validation and config erase. Per-context FIFO worker with up to 256 pending tasks and 512 tracked task results.
- `postlain_controller`: separate C++20 static library, existing Master/Lifecycle/Capability/Policy/Resource orchestration using only the public Foundation C ABI and explicit module contracts.
- `sdk/cpp/`: C++ RAII convenience facade with runtime ABI 1.1 guards, not a third binary.
- `foundation/tests/`: C ABI, frozen legacy C ABI, C++ SDK and deterministic cancellation/failure/event qualification tests; Controllers have independent native tests.
- `tools/automation/` and `tests/engineering_quality/`: offline engineering governance, no hidden network or runtime behavior.

## Build and verify

Requires CMake >= 3.21 and a C++20 compiler.

```sh
cmake -S . -B out/core -DCMAKE_BUILD_TYPE=Debug -DBUILD_TESTING=ON
cmake --build out/core --parallel
ctest --test-dir out/core --output-on-failure
python3 -m unittest discover -s tests/engineering_quality -v
python3 tools/automation/dependency_guard.py --repo . --json
python3 tools/automation/repository_intelligence.py --repo . --all --json
```

**Contract:** New ABI 1.1 calls require `minor>=1` and a sufficiently large `struct_size`. No C++ exception crosses the ABI. Callbacks and services are borrowed. Externally serialize destruction, callback lifetime and task release/wait of a given ID. Running callbacks cannot be forcibly cancelled. Legacy raw events remain allowed. Config and service registry are in-memory; logs are callbacks only.

**Evidence:** Check current commit's actual test results rather than treating old Linux tests as current. Android/Windows/Apple builds and device validation have not been established by the source alone. No GitHub Actions workflow exists in this repo. ADR: `docs/architecture/decisions/0006-foundation-abi11-qualification.md`.

Read `docs/rules/AGENT_RULES.md`, `PROJECT_RULES.md` and impacted component-local rules/maps before editing. Protect `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/` and `VISION.md`. Older app source remains in Git history at `7b9d831871b740e8ac2c9b20d046837917df9ef4`.
