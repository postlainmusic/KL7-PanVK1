# POSTLAIN | Agent Rules

Scope: instructions for AI coding agents working on this repository. These rules govern **how work is performed**, not what the future architecture must be.

## Before changing anything
- Read `AGENTS.md`, this file, `PROJECT_RULES.md`, and task-specific references.
- Inspect the actual repository state, relevant files, dependencies, device evidence and latest owner-approved decisions. Do not assume removed code still exists.
- Clarify unresolved architecture decisions with the owner **one technical issue at a time**. Do not silently revive legacy rules or choose a Core/Controller/Modules structure on the owner's behalf.

## Execution
- Work on `main` only. One coherent fast-forward commit per approved task; no new branches, history rewrites or changes to `backup_launcher`.
- Implement the approved scope completely; do not silently expand it, substitute mockups/placeholders, or introduce unrelated features.
- Prefer maintainable, testable code, explicit interfaces/errors, predictable lifecycle/cleanup, reproducible dependencies and small change surfaces.
- Use repository automation and selective testing where useful, but do not create build workflows until a build architecture is approved.
- Never claim a modular folder layout alone improves build times. Measure cold/warm builds and dependency invalidation once a build system exists.

## Evidence and reporting
- Distinguish PLANNED, IMPLEMENTED, BUILT, TESTED, VERIFIED, ACCEPTED and RELEASED.
- Report exact commit, changed files, checks executed/not executed, artifacts, real-device verification and blockers. No invented build, benchmark or device results.
- Fix failures from evidence; never hide or disable failing tests to make CI appear green.
- Preserve relevant research, diagnostics and original user feedback; keep reports concise and avoid duplicate status documents.

## Protection
- Never delete or modify user games at `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`, unrelated device files, original branding, or archived research.
- Respect Android non-root security, user consent, privacy, licensing, signing and integrity requirements.
- Keep KL7 GPU/driver research isolated under `driver_build_only/`; driver changes must not automatically become launcher work.

See [engineering rules](POSTLAIN_RULES.md) and [security/acceptance](SECURITY_AND_ACCEPTANCE.md) for detailed task constraints.
