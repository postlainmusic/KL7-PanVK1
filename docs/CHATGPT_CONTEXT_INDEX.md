# POSTLAIN | Current repository context

Owner-approved scope (2026-12-04 onward): three independently compiled core infrastructure libraries. This index supersedes the older two-core text. Historical Launcher/product blueprints are available only in Git history, not active build scope.

## Read first
1. `docs/rules/AGENT_RULES.md` and `docs/rules/PROJECT_RULES.md`.
2. Root `PHD.md`, then local `PHD.md` and `*_RULES.md` for the changed component.
3. Actual root/component `CMakeLists.txt`, the public C ABI/contract headers and relevant implementation before editing.
4. `platform/PHD.md`, `foundation/PHD.md`, `controllers/PHD.md` for component maps.

## Source-of-truth and verification
Foundation schedules; Controller decides; Platform Runtime bridges real host/OS observations to the Controller. Dependencies flow Platform -> Controller -> Foundation via public interfaces. The module descriptor and header-only C++ SDK support these targets; they are not additional runtime cores.

The native targets and *registered* CTest counts below are derived from CMake, not observed test PASS results. Platform tests may be host, mock, cross-compile, or hardware-dependent; consult actual run evidence. Android adapter is first; do not claim unverified platforms, device behavior, GPU control, or CI execution.

Run `python3 tools/automation/repository_intelligence.py --repo . --all --json` after engineering changes. A nonzero exit means a documentation/source governance failure. `--sync-docs` explicitly refreshes generated facts/inventories but never rewrites human-authored descriptions. Check in synchronized documents with code. Also run applicable builds, CTest and ABI consumers, separately.

Protected archives: `assets/`, `feedback/`, `driver_build_only/`, `docs/guides/`, `VISION.md`. No Launcher/Experience/app shell, APK/EXE, identity/distribution or permanent workflow currently authorized.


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
