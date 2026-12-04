# Repository map | Core + Platform Runtime baseline

- `CMakeLists.txt`: three independently compiled static libraries: Foundation, Controllers and Platform Runtime.
- `foundation/`: portable C++20 Foundation, frozen ABI 1.0/1.1/1.2 plus opt-in 1.3 configurable bounded pool, queued priorities, timeouts and stats.
- `controllers/`: Master/Lifecycle/Capability/Policy/Resource consumers of public C ABI, unchanged.
- `platform/`: OS-neutral Platform Host, stable C ABI, permission/capability observations, Controller integration and first Android adapter.
- `contracts/modules/`: C module contracts.
- `sdk/cpp/`: header-only ABI facade.
- `tests/engineering_quality/`, `tools/automation/`: offline governance.
- `docs/rules/`: two global rules; `docs/architecture/decisions/`: ADRs.
- `PLOG.md`: dated task log.
- `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`: unchanged protected archives.

No Launcher, Experience, app releases, APK/EXE or permanent GitHub workflow. Historical pre-cleanup source at `7b9d831871b740e8ac2c9b20d046837917df9ef4`.
