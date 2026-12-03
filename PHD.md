# Repository map | Core-only baseline

- `CMakeLists.txt`: exactly two static libraries Foundation and Controllers.
- `foundation/`: portable C++20 Foundation, ABI 1.0/1.1/1.2, worker, typed config, service lifetime loans, event/log quiescence and native tests.
- `controllers/`: Master/Lifecycle/Capability/Policy/Resource consumers of public C ABI, unchanged.
- `contracts/modules/`: C module descriptors, no feature implementations.
- `sdk/cpp/`: header-only C++ facade, no third compiled core.
- `tests/engineering_quality/`, `tools/automation/`: offline governance and dependency intelligence.
- `docs/rules/`: two global rules; `docs/architecture/decisions/`: ADRs.
- `PLOG.md`: dated completed-task log.
- `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`: protected, unchanged archives.

No Launcher, applications, product releases, APK/EXE or permanent GitHub workflow. Historical pre-cleanup source at `7b9d831871b740e8ac2c9b20d046837917df9ef4`.
