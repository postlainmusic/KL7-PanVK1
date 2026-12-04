# Repository map | Three Core layers + Experience Engine contracts

- `CMakeLists.txt`: four independent native C++20 static targets, connected by one-way public C ABI dependencies.
- `foundation/`: general-purpose portable runtime, bounded task scheduling, memory and service/event mechanisms; Foundation ABI currently 1.6.
- `controllers/`: Master, Lifecycle, Capability, Policy, Resource, recovery and module orchestration; Controller ABI currently 1.6.
- `platform/`: host/OS observations and explicit, policy-bounded Controller integration, platform ABI currently 1.0; Android/host adapters and on-demand GPU test paths are not privileged controls.
- `experience/`: new independent C++20 Experience Engine, public C99 ABI 1.1 and bounded Experience Kernel (shared timeline, state, event routing and frame lifecycle); no renderer or product shell yet.
- `contracts/modules/`: versioned module descriptor and callbacks.
- `sdk/cpp/`: header-only public Foundation SDK.
- `tests/engineering_quality/`, `tools/automation/`: offline governance and regression tests.
- `docs/`: global rules, ADRs and current context index.
- `PLOG.md`: dated engineering history, including retired work.
- `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`: protected archives, not build dependencies.

No active Launcher, full rendered Experience product or release APK/EXE. The owner-approved permanent intelligent CI workflow validates native libraries and optionally builds the existing KL7 diagnostic APK on manual request; it is not a Launcher release. Historical pre-cleanup source: `7b9d831871b740e8ac2c9b20d046837917df9ef4`.

## Source-derived project facts
Use `python3 tools/automation/repository_intelligence.py --repo . --all --json`; these facts must be updated with `--sync-docs` after any relevant CMake/ABI change. Target and test registration are not proof of CI/test PASS.


<!-- POSTLAIN-FACTS:START -->
<!-- Generated from CMake and public ABI headers; not CI results. -->
- Active native libraries: `postlain_foundation`, `postlain_controller`, `postlain_platform_runtime`, `postlain_experience`
- Foundation ABI: 1.6
- Controller ABI: 1.6
- Module contract ABI: 1.1
- Platform ABI: 1.0
- Experience ABI: 1.1
- Foundation CTest registrations: 10
- Controllers CTest registrations: 9
- Platform CTest registrations: 19
- Experience CTest registrations: 5
- Total CTest registrations: 43
<!-- POSTLAIN-FACTS:END -->
