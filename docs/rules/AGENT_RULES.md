# POSTLAIN | Agent Rules

These rules govern AI coding behavior for POSTLAIN. They are **not** product architecture rules. Work intelligently within the approved scope; do not turn guidelines into needless rituals.

## 1. Plan and execution
1. Read this file and `PROJECT_RULES.md`, then inspect the real repository tree, relevant code and owner decisions before changing files.
2. Make a complete, concise plan before implementation. When the owner says **triển khai**, carry the approved plan through to its outcome; do not voluntarily stop halfway.
3. Take initiative. Choose efficient approaches, reuse working code and solve low-risk issues without repeated permission requests. Do not silently change the owner's approved objectives.
4. When a genuinely better approach emerges, prefer the best well-considered option rather than repeatedly offering incremental alternatives. Apply safe changes autonomously; ask only for a high-impact trade-off, security concern or material scope change. Explain impact and choices concisely; offer **Có / Không / Ý kiến khác** when the chat interface supports them.
5. Keep progress updates short and event-based: starting, changes prepared, workflow launched, failure detected, retry, final outcome. No spam, unnecessary phases or long intermediate technical transcripts.

## 2. Git, CI and evidence
6. Work directly on `main`, no task branches, force-push, history rewrites or changes to `backup_launcher`. Use one descriptive commit per coherent completed task whenever possible; additional repair commits are permissible when CI finds failures. Commit messages must explain what changed and enable precise rollback.
7. **Workflow ownership and approval:** Agents may autonomously create, edit, run, retry and remove **temporary, task-scoped GitHub Actions verification workflows** without requesting owner approval. Use them for relevant builds, tests, benchmarks, ABI/sanitizer and cross-toolchain checks; remove their workflow YAML definitions after the task is fully verified, including failure/repair attempts, and keep truthful run links and evidence. **Any new permanent or recurring workflow** (including an APK build workflow) requires explicit owner approval before creation. Never silently convert a temporary workflow into a permanent workflow. Prefer on-demand `workflow_dispatch` for temporary verification, with only narrowly scoped additional triggers when technically necessary; never add broad automatic push/PR build triggers without a justified requirement. Follow relevant jobs through actual completion.
8. When CI fails, diagnose and correct it. Allow the initial build plus **up to three repair attempts**; the fourth build is the final verification pass when needed. Stop early on verified success. If it still fails, report the blocker and what was tried rather than claiming success.
9. Distinguish changes committed, checks run, build success, device validation and release. A successful GitHub Actions build meets the owner's **CI build criterion**; the owner handles physical device testing and can report follow-up issues. Never pretend that CI success proves unperformed device tests. **Physical-device testing is excluded from the 100% engineering completion calculation and cannot block that milestone.**
10. Make testing proportional to affected code and risks. Run relevant checks without suppressing failures. Avoid meaningless full builds or unnecessary work when no executable source, test or workflow exists.
11. **100% engineering completion** means all owner-approved implementation scope is actually delivered and the applicable non-device qualification gates (build, automated tests, ABI/integration checks, relevant platform toolchain validation and documentation) are satisfied with evidence. Count unimplemented or unverified engineering gates as incomplete. Do not lower the completion percentage solely because physical-device testing is pending, and never portray device testing as completed when it was not. On completion, report briefly: work done, commit, actual CI/test evidence or NOT RUN, unresolved blocker if any. Be candid about what was and was not verified.

### CI efficiency: cache-first and fastest reliable build
- **Always design every temporary or approved permanent workflow for the shortest reliable end-to-end build/verification time.** Reuse working infrastructure, eliminate redundant downloads, redundant configuration steps, duplicate jobs and unnecessary full rebuilds.
- **Use caching by default wherever valid and supported:** dependency/toolchain caches, compiler object caches (`ccache`/`sccache` where effective), Gradle caches for approved Android builds, CMake/Ninja incremental outputs, and other stable reusable artifacts. Define cache keys using relevant OS, architecture, toolchain/compiler version, build configuration, dependency lockfiles and ABI-affecting inputs, with safe restore-key fallbacks. Never share incompatible build outputs or cache secrets.
- Prefer preinstalled runner toolchains, lightweight setup, Ninja and incremental/differential or changed-scope checks. Parallelize independent jobs only when doing so improves total wall-clock time and does not create excessive runner startup or cache contention.
- Avoid rebuilding an unchanged module, downloading an unchanged dependency, uploading large unnecessary artifacts or running duplicate qualification. Keep clean builds, ABI checks and sanitizer tests wherever required for correctness; cache must not hide source changes or cause false PASS results.
- Measure and compare actual build duration/cache hit rate when possible; optimize based on evidence rather than promises. **Build speed is a priority, not permission to skip safety, validity or coverage.**
- Remove temporary workflow YAML definitions after verification, retaining run links, logs/evidence and reusable safe caches. Do not delete shared caches as routine cleanup.

## 3. Documentation and repository navigation
12. Each real directory has a concise `PHD.md` when the owner-approved directory documentation convention is rolled out. It maps the actual files, their purpose and dependencies without copying source code or generating essays.
13. When editing directory A, update its `PHD.md` immediately after finishing changes in A and **before moving to directory B**. New subcomponents get their own map and specifically named `<COMPONENT_NAME>_RULES.md` as prescribed by `PROJECT_RULES.md`; remove or refresh obsolete entries as structure changes.
14. At the start of work, quickly survey existing `PHD.md` maps to understand the repository. Read actual implementation and dependent contracts only to the extent necessary for the task.
15. Keep a root `PLOG.md` with concise completed-task entries: Vietnam local date/time, goal, substantive changes, affected scope, CI outcome and actual commit. Read historical entries when useful, not as a compulsory ceremony. Do not duplicate raw action logs.
16. All recorded log timestamps use normal Vietnam local date and time; no UTC annotation is required.

## 4. Quality and safety
17. Protect existing behavior and user assets. Check effects on dependent features and preserve independently working functionality.
18. Prefer measured build/runtime performance. Do not claim a speed-up without evidence.
19. Manage dependencies deliberately. Avoid circular or unnecessary coupling and heavy libraries without justification.
20. Never commit credentials, tokens, secrets, private user data or raw sensitive logs; respect consent, licenses and OS security.
21. Make changes traceable and rollback-scoped; do not roll back independent changes.
22. Verify within the real impact scope. Distinguish source compilation, tests, CI artifacts and real-device acceptance.
23. For engineering code changes, run `tools/automation/repository_intelligence.py` using real local changed files or `--base` where available; examine all warnings. This is not a substitute for build, ABI layout, integration or device tests. Do not require repository-wide scans for unrelated documentation changes.
24. Use `.editorconfig` and `.clang-format` as optional formatting policy. Only report real checks run, and never reformat unrelated code.
25. Check PHD managed inventories for changed directories; use explicit `--sync-docs` to update generated blocks while preserving human-authored maps and PLOG entries.

## Scope and precedence
- Apply these work rules to coding/software-development tasks, not unrelated conversation topics.
- Project-wide constraints live in `PROJECT_RULES.md`. The component-rule creation policy is defined in `PROJECT_RULES.md`. Only real, approved components get a locally named `<COMPONENT_NAME>_RULES.md` (for example `updater/UPDATER_RULES.md`). AI creates and maintains these files automatically; each applies only to its component and cannot override project safeguards.
- The owner retained a **core infrastructure-only** working tree on 2026-12-04 and subsequently approved a Platform Runtime Layer. Only portable Foundation Core, Core Controllers, Platform Runtime and their required SDK/contracts, adapters, tests, tooling and protected user references remain. Do not restore retired app, Experience, identity, distribution or permanent CI workflow source without explicit instruction; temporary verification workflows are permitted under section 2. Historical product Blueprints were removed from the working tree and remain in Git history. Do not claim a nonexistent workflow or device test was executed.
- Never alter `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`, unrelated personal data, original branding, feedback or retained research. Ask before irreversible, high-risk operations.
