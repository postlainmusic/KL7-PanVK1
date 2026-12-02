# POSTLAIN | Engineering rules

These are operating rules for rebuilding from a documentation-only baseline. They do not prescribe a fixed Core/Modules architecture.

## Workflow and repo
- Work only on `main`; one coherent fast-forward commit per task. Never rewrite history, create branches, or modify `backup_launcher`.
- Before editing inspect existing files, interfaces, device evidence, diagnostics, dependencies and relevant user decisions. Implement the most recent owner-approved scope; do not substitute placeholders.
- Maintain truthful status: PLANNED, IMPLEMENTED, BUILT, TESTED, VERIFIED, ACCEPTED, RELEASED. Report exact commit, checks run/not run, artifacts, real-device validation and blockers.
- Current branch is **not buildable**: Android/GPU sources, old build scripts and workflows were deliberately removed. Only add a new build architecture with explicit instruction.

## Maintainable engineering
- Prefer small, testable components with typed contracts, explicit errors, lifecycle/cleanup handling and a directed dependency graph. Do not predetermine Core Pro+, PRISM/LINGUA/CONTINUUM internals before the architecture is approved.
- When source exists: run relevant compiler/lint/unit/integration/regression/negative tests, measure before/after impact, and do not disable failing tests merely for a green CI result.
- Optimize build speed with measured cold/warm baselines, dependency analysis, caching and selective work. **Never assert that moving files alone produces independent builds.** The KL7 GPU/driver scope is isolated under `driver_build_only/` and must not trigger a launcher APK build.
- Prefer licensed maintained dependencies, reproducible versions and clear API/ABI compatibility. Track security risks, blockers and technical debt in issues; close only with evidence. Maintain accurate docs without producing redundant phases or status reports.
- Signed update/install, module packaging and release pipelines are future implementation choices, not required architecture. Any released artifact must have integrity/provenance checks, rollback guidance and suitable signing.

## Unbreakable protection
- Keep the approved metallic P branding, user feedback and physical-device research. Preserve every original report/blob when reorganizing files.
- Never delete or mutate `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/` or unrelated device data. Respect non-root Android security/consent, privacy, licensing and signing constraints.
- Check real device behavior independently from CI or documentation; never claim Vulkan loader success equals driver activation or a runnable game.

## Domain references
- [Product and design](PRODUCT_AND_DESIGN.md)
- [Security, data and acceptance](SECURITY_AND_ACCEPTANCE.md)
- [Isolated KL7 driver rules](../../driver_build_only/RULES.md)
- [KL7 measurements](../../driver_build_only/research/gpu/KL7_DEVICE_HISTORY.md)

Commercial trial duration, exact build KPIs and future module layouts are **product options or hypotheses**, not compulsory technical gates. 
