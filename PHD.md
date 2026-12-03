# Repository map | Core-only baseline

- `CMakeLists.txt`: exactly two native static library targets, Foundation and Controllers, no application packaging.
- `foundation/`: portable C++20 core with append-only C ABI 1.1, tasks, events, config, logging and native C/C++ tests; local maps/rules.
- `controllers/`: existing Master, Lifecycle, Capability, Policy and Resource source and native tests consuming public Foundation ABI.
- `contracts/modules/`: C-compatible module descriptors; no feature implementations.
- `sdk/cpp/`: Foundation header-only C++20 facade, no third native core.
- `tests/engineering_quality/`: offline engineering governance unit tests.
- `tools/automation/`: dependency checks and repository intelligence; no build/deploy workflow.
- `docs/rules/`: two global rule sets; `docs/architecture/decisions/`: retained ADRs including ABI 1.1.
- `PLOG.md`: append-only chronological repository changes.
- `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`: protected, unchanged references, excluded from active build.

**Absent on purpose:** products, app platforms, Experience, distribution, services, GitHub Actions workflows, APK and EXE. Recoverable source before cleanup: `7b9d831871b740e8ac2c9b20d046837917df9ef4`.
