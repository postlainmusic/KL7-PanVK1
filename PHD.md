# Repository map | Core-only baseline

- `CMakeLists.txt`: builds exactly `postlain_foundation` and `postlain_controller`; no application or packaging.
- `foundation/`: portable C++20 Foundation, public C ABI and native tests; local `FOUNDATION_RULES.md` and PHD maps.
- `controllers/`: Master, Lifecycle, Capability, Policy and Resource source, C ABI and native tests; local rules/PHD maps.
- `contracts/modules/`: C99 module descriptor used for Controller registration and lifecycle, not an implemented feature module.
- `sdk/cpp/`: public header-only Foundation C++20 client facade.
- `tests/engineering_quality/`: offline tooling/governance unit tests.
- `tools/automation/`: read-only dependency and repository intelligence checks; no CI triggers or publishing.
- `docs/rules/`: the two active project-wide rules.
- `docs/architecture/decisions/`: retained Foundation/Controller/governance ADR 0001–0005, historical references only.
- `docs/CHATGPT_CONTEXT_INDEX.md`: focused context entrypoint.
- `PLOG.md`: append-only repository history.
- `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`: unchanged protected user assets, research and design references, excluded from active build.

**Absent on purpose:** `products/`, `platforms/`, `experience/`, `services/`, `distribution/`, `.github/workflows/`, Android/Windows applications and APK automation. Previous implementation remains in Git history at `7b9d831871b740e8ac2c9b20d046837917df9ef4`.
