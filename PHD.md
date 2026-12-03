# Repository map

**Current state:** documentation and preserved research only; PAMA is a planned architecture, not a scaffold or compiled product.

- [Master Blueprint](docs/MASTER_BLUEPRINT.md): authoritative product and technical constraints (chapters 1–30).
- [Repository Architecture](docs/REPOSITORY_ARCHITECTURE.md): the one PAMA ownership tree, dependency/ABI boundaries, build, quality and roadmap strategy.
- [Project Rules](docs/rules/PROJECT_RULES.md) and [Agent Rules](docs/rules/AGENT_RULES.md): two project-wide rule sets.
- `assets/`, `diagnostics/`, `feedback/`, `driver_build_only/`: existing data/branding/research; GPU driver never links into Launcher.
- `PLOG.md`: completed tasks and evidence.

**Not present:** planned Foundation/Controller/product source trees, runnable APK/Windows app and CI workflow. Do not create placeholder components or rules before implementation starts.

## Implemented engineering directories

- `tools/automation/`: actual offline dependency guard and its local map/rules.
- `tools/diagnostics/`: local command duration/error probe and local map/rules.
- `tests/engineering_quality/`: six unit tests and local map/rules.
- `docs/architecture/decisions/`: ADR 0001 for tool-first baseline. No app source or CI yet.
