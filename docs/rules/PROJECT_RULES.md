# POSTLAIN | Project Rules

These are the project-wide decisions and boundaries of POSTLAIN. Agent working behavior is defined separately in [Agent Rules](AGENT_RULES.md). Per-component rules belong only to components that actually exist.

## Product and scope
- POSTLAIN is an offline-first, multi-platform ecosystem; optional accounts are a future product choice.
- Target order: Android first, then Windows, macOS, iOS, Linux and Web. Platform-specific implementation decisions must be validated separately.
- First product focus: premium landscape console launcher, cinematic experience with minimal, responsive interaction. PS5 is a benchmark for interaction and layout, **not** authorization to copy Sony trademarks, sounds, code or copyrighted artwork.
- Preserve approved metallic silver P at `assets/branding/appicon.png`, user feedback and original design research.
- Initial console destinations: HOME, LIBRARY, SYSTEM. CINEMA is not currently implemented and cannot be represented as working. Touch and controller support (including EGP7601 remapping) must be proven on real devices when implemented.
- Product licensing, trial/pricing, distribution, and exact performance targets are not automatically build gates before separate design, implementation and validation.

## Code and architecture boundaries
- The future Foundation Core, Core Controller, services, platform adapters, libraries, module packaging and game runtimes are **not yet architecturally approved**. Agree on each technical issue with the owner before coding.
- Aim for small, portable, independent components and rapid selective builds. Component boundaries, cached artifacts and dependency graphs must be verified, not assumed. Changing the executable package may still require APK assembly even when Core compilation is cached.
- The **component-rule creation policy lives in this `PROJECT_RULES.md`**, not in a global `COMPONENT_RULES.md`. When an approved, real component is created, the AI automatically creates a short, component-specific rule file **inside that component** named `<COMPONENT_NAME>_RULES.md` (for example `updater/UPDATER_RULES.md`) and its directory map `PHD.md`. Rules must describe that component's actual responsibilities, interfaces, dependencies, safety constraints and verification requirements, not copy generic rules. When B is split into C and D, AI creates `C_RULES.md` and `D_RULES.md` inside their respective component directories, and updates B's documentation. No automatic blanket inheritance of B-only constraints; every component must obey this project's shared safety boundaries.
- A component only depends on explicitly required interfaces/contracts of other components. Avoid circular dependencies and surprise global configuration changes.
- Do not silently regenerate obsolete architecture, restore removed source, copy private third-party implementations, or add build workflows without owner approval.
- Isolate `driver_build_only/` GPU research from the launcher and its APK build. Driver build scope must remain independent.

## Security and integrity
- Support Android non-root and platform permission/consent rules. Do not bypass OS security, silently install APKs, or claim access the OS will not grant.
- Preserve user games, game saves, source files and other private data. Never modify `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`.
- No credentials, tokens, private keys or sensitive identifiers in repository commits or reports. Validate downloaded code and third-party licenses before future integrations.
- Preserve a known-good rollback path for future releases. Document actual evidence; do not infer graphics activation or working gameplay from a loader test.
- Do not enforce unmeasured APK-size, CI-duration, FPS, memory or startup budgets. Establish baselines before performance claims.

## Documentation
- Exactly two active project-wide rule sets: this file and `AGENT_RULES.md`. Individual `<COMPONENT_NAME>_RULES.md` files are local to their own components, not a third project-wide rule set.
- The AI owns creating and maintaining component-local rule files automatically as components are actually created, changed, split, merged or retired. It must not invent component directories or rule files in advance.
- Before editing a component, read its local rules. For dependent components, inspect only the necessary contracts or local rules, not every unrelated component.
- `PHD.md` will be a short directory map, updated after code edits in each directory before moving to the next.
- `PLOG.md` will be the single root changelog for completed tasks, timestamped in Vietnam local time. Historical reads are optional and contextual.
- Treat files under `docs/guides/` as preserved historical design references and observations, **not** additional binding rules when they conflict with the latest owner-approved plan.

## Current status
This repository is a documentation/research baseline with no runnable launcher or build workflow. The current task only clarifies component-rule naming and ownership; it does not authorize source creation, component scaffolding or APK compilation.
