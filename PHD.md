# Repository map

**Current state:** PAMA has real portable Foundation C++20 source and developer tooling; Launcher products/Android/Windows shells remain unimplemented.

- [Master Blueprint](docs/MASTER_BLUEPRINT.md): authoritative product and technical constraints (chapters 1–30).
- [Repository Architecture](docs/REPOSITORY_ARCHITECTURE.md): the one PAMA ownership tree, dependency/ABI boundaries, build, quality and roadmap strategy.
- [Project Rules](docs/rules/PROJECT_RULES.md) and [Agent Rules](docs/rules/AGENT_RULES.md): two project-wide rule sets.
- `assets/`, `diagnostics/`, `feedback/`, `driver_build_only/`: existing data/branding/research; GPU driver never links into Launcher.
- `PLOG.md`: completed tasks and evidence.

**Not present:** Controllers, Launcher/product app shells, runnable APK/Windows app and CI workflow. Do not create placeholder components or rules before implementation starts.

## Implemented engineering directories

- `tools/automation/`: actual offline dependency guard and its local map/rules.
- `tools/diagnostics/`: local command duration/error probe and local map/rules.
- `tests/engineering_quality/`: six unit tests and local map/rules.
- `docs/architecture/decisions/`: ADR 0001 for tool-first baseline. No app source or CI yet.

## Implemented native code

- `CMakeLists.txt`: real CMake/CTest Foundation-only build entry.
- `foundation/`: single static C++20 native target, C ABI header, actual mechanisms, C/C++ tests, local maps/rules.
- `sdk/cpp/`: C++20 header-only Foundation facade and local map/rules.
- `docs/architecture/decisions/0002-foundation-core-first-implementation.md`: ABI/ownership, current limits, build evidence and next gate.
