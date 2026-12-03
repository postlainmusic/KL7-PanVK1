# POSTLAIN | Project Rules

These are the project-wide decisions and boundaries of POSTLAIN. Agent working behavior is defined separately in [Agent Rules](AGENT_RULES.md). Per-component rules belong only to components that actually exist.

## Product and scope
- POSTLAIN is an offline-first, multi-platform ecosystem; initial app identity is mandatory, with offline leases; public web/download remains anonymous.
- Development order: Android -> Windows -> macOS -> iOS -> Linux. Initial commercial launch targets Android + Windows together after validation. Web/PWA is explicitly excluded as a product platform; ordinary authorized online services remain possible.
- First development focus: premium landscape console launcher and Gaming; first commercial release requires an agreed end-to-end Full Ecosystem on Android + Windows, with appropriate platform support/fallbacks and completed Quality Gates. Prioritize cinematic immersion, minimal functional interaction and a signature brand experience. PS5 is a benchmark for interaction and layout, **not** authorization to copy Sony trademarks, sounds, code or copyrighted artwork.
- Preserve approved metallic silver P at `assets/branding/appicon.png`, user feedback and original design research.
- Initial console destinations: HOME, LIBRARY, SYSTEM. CINEMA is not currently implemented and cannot be represented as working. Touch and controller support (including EGP7601 remapping) must be proven on real devices when implemented.
- Official themes are authored/published only by POSTLAIN. Free themes retain premium quality; optional paid Signature Collections offer distinct art/interaction/sonic experiences. Community suggestions and beta feedback are welcome, but public theme submissions/marketplace are not a product target.
- Product licensing and commercial direction follow `docs/ECOSYSTEM_MASTER_BLUEPRINT.md`; legal/provider validation, exact implementation and measured targets remain open. Do not imply performance claims or working platform features.

## Code and architecture boundaries
- The Foundation Core, hierarchical Core Controller, services, hybrid modules and platform adapters have an **approved architecture direction** in `docs/MASTER_BLUEPRINT.md`. Technical implementation choices are delegated to the assistant under those constraints, subject to empirical validation and ADRs. Ask for owner approval on material user experience, product scope, security or commercialization changes; never treat architecture approval as authorization to fabricate an implementation.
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

## Ecosystem precedence
- Follow `docs/ECOSYSTEM_MASTER_BLUEPRINT.md` for newer cross-repository decisions; preserve native architecture and UX detail in `docs/MASTER_BLUEPRINT.md`. Internal finance assumptions remain private.

## Current status
This repository now has locally tested C++20 Foundation and Master/Lifecycle and Capability/Policy/Resource Controllers library plus the Linux-host-tested Experience reference library and engineering tools, plus native Launcher/Android developer shell source, but no verified Android/Windows package or CI workflow. The six product-design decision groups and their latest decisions are governed by `docs/MASTER_BLUEPRINT.md`. Documentation approval does not authorize source scaffolding or APK compilation.
