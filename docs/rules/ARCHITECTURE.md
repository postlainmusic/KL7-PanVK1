# POSTLAIN Architecture and Modular Platform Rules

Status: governing design specification; not proof that every capability is implemented.
Target: `postlainmusic/KL7-PanVK1`, default branch `postlain-console-v4`.
Last consolidated: 2026-12-01.

## Mission
- Build one POSTLAIN ecosystem, not disconnected apps. Android only for active builds; portable core contracts remain for later multiplatform expansion. No current PC app or desktop build.
- One monorepo, shared platform contracts and adaptive identity. Own the core where justified; reuse eligible libraries with license review.
- Offline-first; account optional for basic functions. Commercial trial of two days then paid is a product requirement, subject to implementation and applicable platform policy.
- Prioritize working features, reliability, coherent architecture, UX, automation, performance and then expansion.
- Console Mode is the primary landscape experience; phone-mode launcher is a separate portrait experience. Android HOME role requires user consent, never assume system privileges.

## Repository ownership
See [repository map](../architecture/REPOSITORY_MAP.md). Preserve vendor Mesa/PanVK source and its transitive Windows-related internals; remove POSTLAIN first-party PC products only. Check module DAG, CI triggers and native driver dependencies before any physical source relocation.

## Module responsibilities
- CORE PRO+: Android lifecycle, permissions, system integration, shared services and contracts.
- UI / PRISM: theme tokens, resources, scalable rendering and consistent identity.
- LINGUA: internationalized content and per-module localization.
- CONTINUUM / Updater: signed manifests, staged downloads, activation, rollback, user notification.
- GPU System: hardware inventory, driver eligibility, native probes and stock fallback.
- GAME RUNTIME: POSTLAIN-owned game execution contract and engine implementation.
- DATA ANALYZER: safe metadata/index extraction of personal game files.
- CINEMA: YouTube and local media experience; optional backend extraction is not assumed done.
- STORAGE: safe folder contract, scoped access, migration, quotas and preservation.
- DIAGNOSTICS: bounded two-way commands, structured evidence and privacy controls.
- HOME / LIBRARY / SYSTEM: first-party console surfaces and package/game discovery.
- Any module change must declare its contracts, compatibility, dependencies, migration, UI/theme/lingua integration, diagnostic events, acceptance tests and rollback. No dependency cycles.

## Modular update invariants
1. Core APK retains the minimum required shell, Android integration and code that must legally/technically ship inside the APK. Do not bundle PanVK into the APK.
2. Separate eligible data/resources/native packages, each with immutable module ID, version, ABI/API and hardware constraints, digest and signature.
3. First installation resolves and downloads the **compatible** module set automatically when permissions, network, trust and platform constraints allow. Provide observable failure/retry states.
4. Only one activated version of each module ID persists after cleanup; a temporary staged version may coexist before atomically switching.
5. Only changed modules should rebuild and distribute; never claim a module-only update is a core APK update.
6. Signed manifest + pinned trust, SHA-256, resource bounds, archive allowlist, ELF/ABI checks, API level and hardware matching are prerequisites. Manifest generation must resist rollback.
7. Download in background according to policy; defer activation while game/video/PiP session is active. Resume/retry interrupted transfers; respect metered/unmetered user setting.
8. Prefer safe hot reload for resource-only modules; restart safely when required. Native code/libraries may require process recreation. No unconditional non-root APK relaunch or silent install claim.
9. Group related module changes into a detailed persistent notification containing factual version and changelog. The explicit Close action dismisses when appropriate.
10. Stage, health-check and preserve a last-known-good activation or stock fallback when feasible. Structural acceptance does not prove late gameplay health; report separate phases.
11. Cloudflare authenticated delivery / signed signals and GitHub releases are distribution infrastructure; polling is not true real-time push. Do not claim WebSocket Durable Objects exist until deployed.
12. Module data updates may avoid reinstalling an APK. Changes to Android APK code, manifest, native placement restrictions or signing still require an APK update through permitted OS installation flow.

## Storage contract
```text
/storage/emulated/0/POSTLAIN_LAUNCHER/
├── Games/                    # ABSOLUTELY PROTECTED
└── launcherdata/
    ├── Analyzer/  Artwork/  Backups/  Cache/  Cinema/
    ├── Config/  Drivers/  Languages/  Logs/  Manifests/
    ├── Media/  Mods/  Modules/  Music/  Profiles/
    └── Runtimes/  Saves/  Screenshots/  Themes/  Updates/
```
- Never delete, mutate or overwrite `Games/` in migration/update/cleanup. Reject traversal and symlink attacks; never follow untrusted links.
- First-time schema migration may remove **authorized legacy public POSTLAIN-owned data outside Games** per the existing explicit decision, **only once**, with a tested migration version, verification and disposable-fixture rehearsal. Never delete unrelated user files. Preserve installed APK-private data unless expressly designed otherwise.
- Avoid parallel duplicated directories and unversioned ambiguous modules. Folder names do not establish trust. Executable trusted payloads stay in appropriate protected app-private storage; public modules are mirrors/data.
- Prefer SAF and scoped storage where appropriate. Broad storage permission is not a substitute for a defensible permission rationale.
- Preserve saves and user content unless there is a separately approved destructive operation, even if a directory is under launcherdata.

## Architecture change gates
- Inspect the existing layout and dependencies before touching code. Prefer incremental patches with explicit compatibility contracts and migration.
- Enforce theme + localization + diagnostics adoption for newly built components; preserve package-added/removed signals and Android lifecycle.
- Do not assert that modular extraction, production signing, physical KL7 acceptance, true real-time push, automatic foreground relaunch or GTA V execution has been achieved without independent evidence.
- Reference current implementation truth at [modular status](../modular/POSTLAIN_MODULAR_PLATFORM_STATUS.md).
