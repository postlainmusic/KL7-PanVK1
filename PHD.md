# Repository map | Foundation + Controllers + Platform Runtime

- `CMakeLists.txt`: three independent native C++20 static targets, connected by one-way public C ABI dependencies.
- `foundation/`: general-purpose portable runtime, bounded task scheduling, memory and service/event mechanisms; Foundation ABI currently 1.6.
- `controllers/`: Master, Lifecycle, Capability, Policy, Resource, recovery and module orchestration; Controller ABI currently 1.6.
- `platform/`: host/OS observations and explicit, policy-bounded Controller integration, platform ABI currently 1.0; Android/host adapters and on-demand GPU test paths are not privileged controls.
- `contracts/modules/`: versioned module descriptor and callbacks.
- `sdk/cpp/`: header-only public Foundation SDK.
- `tests/engineering_quality/`, `tools/automation/`: offline governance and regression tests.
- `docs/`: global rules, ADRs and current context index.
- `PLOG.md`: dated engineering history, including retired work.
- `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`: protected archives, not build dependencies.

No active Launcher, Experience, app release, APK/EXE, or permanent GitHub Actions workflow. Historical pre-cleanup source: `7b9d831871b740e8ac2c9b20d046837917df9ef4`.

## Source-derived project facts
Use `python3 tools/automation/repository_intelligence.py --repo . --all --json`; these facts must be updated with `--sync-docs` after any relevant CMake/ABI change. Target and test registration are not proof of CI/test PASS.


<!-- POSTLAIN-FACTS:START -->
<!-- Generated from CMake and public ABI headers; not CI results. -->
- Active native libraries: `postlain_foundation`, `postlain_controller`, `postlain_platform_runtime`
- Foundation ABI: 1.6
- Controller ABI: 1.6
- Module contract ABI: 1.1
- Platform ABI: 1.0
- Foundation CTest registrations: 10
- Controllers CTest registrations: 9
- Platform CTest registrations: 19
- Total CTest registrations: 38
<!-- POSTLAIN-FACTS:END -->
