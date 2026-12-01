# POSTLAIN ENGINEERING STANDARD 2.0

Repository operating rules — owner-approved long-term standard.

**REQUIRED READING.** Read this file in full before inspecting, editing, or automating any work in this repository. This also applies to read-only work. The root `AGENTS.md` points here. Applicable upstream license and contribution requirements still apply.

## Branch discipline (mandatory)
- **Only branch:** `postlain-console-v4` is the permanent default and the only permitted development branch. Never create or recreate a branch locally or remotely. This includes feature, fix, release, experiment, automation, temporary, and recovery branches.
- Put authorized changes on `postlain-console-v4` with focused, fast-forward commits. Reconcile concurrent work on the existing branch before publishing.
- Never delete, rename, force-push, or rewrite `postlain-console-v4`. Keep the GitHub default branch set to this exact name.
- If a legacy branch appears, check its PR status, commit history, and file changes before requesting its removal. Integrate useful unmerged changes on `postlain-console-v4` first. Squash-merged branches can be removed once their merged commits and resulting changes are verified on the default branch.
- GitHub enforcement requires an active branch ruleset restricting creation on all branch refs and a separate ruleset blocking deletion and non-fast-forward updates on `postlain-console-v4`. Normal fast-forward updates to the default branch must remain available.


## Build and workflow rules (mandatory)
- Before any build, test build, packaging, or publication task, people and AI agents must read `AGENTS.md`, `POSTLAIN_RULES.md`, and the relevant workflow file below in full. For Android or GPU builds, also read `.github/actions/postlain-panvk/action.yml`.
- Keep exactly two permanent workflow files by default. Put routine platform checks, build jobs, and release jobs in the matching file. Temporary test-only workflows are permitted only when necessary under the exception below.
  - `(ANDROID) POSTLAIN`: `.github/workflows/postlain-build.yml`
  - `(GPU) POSTLAIN`: `.github/workflows/postlain-gpu-driver.yml`
- Temporary workflow exception: use `temp-<purpose>.yml` (or `.yaml`) on the existing default branch only, for scoped tests or smoke checks that cannot reasonably use the permanent workflows. Use minimal permissions, no release/publication jobs, and no schedule. If a test fails, fix and retry the same workflow; preserve the successful run evidence and delete the temporary file immediately after PASS, before the next regular build or task completion. Report any blocked cleanup explicitly; never leave a temporary workflow as a permanent pipeline.
- Prefix every workflow, run, and job display name with its own platform label. For manual builds use **Run workflow** on the matching Actions entry. Publication runs only on eligible pushes. The Android production-tag signing guard still applies.
- The owner retired PC-specific code and CI on 2026-12-01. Retain platform-neutral JDK contracts and Android/GPU provenance. Preserve caches, signing, artifacts and the Android build-number offset.

## Change delivery and verification
- Prefer direct commits to the default branch. Before editing, inspect current code, `feedback/` (if relevant), workflows and recent commits.
- Build and verify what is actually possible. Clearly distinguish source changes, workflow execution, APK generation, and testing on a physical TECNO KL7.
- Keep existing POSTLAIN UI and its consistent cinematic console interaction style. For CINEMA, prioritize just **YouTube** and **Local**; Netflix-style discovery, Sony-inspired console navigation, and accessible official YouTube controls.
- Do not remove unreviewed feedback or source files. Preserve upstream Mesa source requirements and their policies. AI-generated changes must keep the existing `Generated-by: LLM` commit trailer where applicable.

## Required end-of-task cleanup
1. Confirm default branch contains the finished commits.
2. Confirm the repository has exactly the Android and GPU workflow files after successful temporary-test cleanup.
3. Review repository branches, PRs and incomplete builds. Delete only confidently redundant branches.
4. Report any branch or workflow retained because it contains unique work or is still in use.

## Diagnostics-first and source ownership (mandatory)
- Before every task read [report index](diagnostics/reports/latest.json), [diagnostic guide](diagnostics/reports/README.md), relevant latest GitHub Issues and [repository map](docs/architecture/REPOSITORY_MAP.md).
- The reports index is sanitized metadata, **not** raw user logs or proof of device health. The scheduled Android relay refreshes it when data changes.
- Validate changes with `python3 ci/verify_repo_structure.py` and keep first-party PC code retired.

## POSTLAIN master-rule index (mandatory)
This file and `AGENTS.md` are the top-level repository operating rules. The following domain documents govern all work in their areas. Read every document relevant to the task before editing, and all of them when changing shared core, infrastructure, security, or platform architecture. These files are **requirements and acceptance criteria**, not claims that features are already implemented.

- [Architecture and modular platform](docs/rules/ARCHITECTURE.md)
- [GitHub, builds and CI/CD](docs/rules/BUILD.md)
- [Console, Cinema, design, controller, Theme and Lingua](docs/rules/DESIGN.md)
- [GPU, Game Runtime and Data Analyzer](docs/rules/GPU_RUNTIME.md)
- [Security, privacy, signing and licenses](docs/rules/SECURITY.md)
- [Evidence, diagnostics and acceptance](docs/rules/ACCEPTANCE.md)

- [AI ENGINEERING](docs/rules/AI_ENGINEERING.md)
- [CODE QUALITY](docs/rules/CODE_QUALITY.md)
- [TESTING](docs/rules/TESTING.md)
- [PERFORMANCE](docs/rules/PERFORMANCE.md)
- [DEPENDENCIES](docs/rules/DEPENDENCIES.md)
- [API CONTRACT](docs/rules/API_CONTRACT.md)
- [RELEASE](docs/rules/RELEASE.md)
- [DATA](docs/rules/DATA.md)
- [TECHNICAL DEBT](docs/rules/TECHNICAL_DEBT.md)
- [DOCUMENTATION](docs/rules/DOCUMENTATION.md)

### Consolidated non-negotiable practices
1. Implement **functional behavior**, not fake UI, placeholder engine support or a green build represented as user acceptance. Work to the approved scope; report concrete blockers rather than claiming unsupported completion.
2. The user's most recent explicit decision takes precedence over older product requirements, while platform limits, licenses and security remain binding. If the new decision conflicts with a repository process rule, update the process rule explicitly and safely first.
3. Single branch, no disposable branches; temporary test workflows only under the build-rule exception; no unreviewed deletions, no redundant test commits. One focused commit per coherent change. Preserve and reconcile concurrent upstream changes.
4. Preserve `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/` unconditionally during migrations and updates. Test any deletion of legacy POSTLAIN-owned data on a disposable fixture. Never touch unrelated user files.
5. Core APK and signed modules have distinct update/activation rules. Check real GPU/device compatibility and safe fallback. No `dlopen`-means-gameplay, no silent APK install/relaunch promises.
6. POSTLAIN must own its GAME RUNTIME implementation; NGLauncher is a reference, not a substituting external launcher. Do not copy unlicensed third-party code.
7. Maintain one unified cinematic POSTLAIN console identity, approved metallic P, accessible controller navigation, theme awareness, English-default language architecture and truthful device screenshots.
8. Every feature integrates protected diagnostics and clear error reports. Real TECNO KL7 end-to-end evidence is required before marking device features VERIFIED/ACCEPTED.
9. Permanent CI stays scoped to the Android and GPU workflows; necessary temporary test workflows follow the exception above. No new PC code or workflows until separately authorized.
10. No dev credentials as production trust, no exfiltration or unsafe remote commands, no removal of unfinished issues/feedback.

### Status and source of truth
- The canonical live branch is `postlain-console-v4`; these documents are the long-lived repo source of truth, independent of any ChatGPT memory summary.
- Use [the modular implementation status](docs/modular/POSTLAIN_MODULAR_PLATFORM_STATUS.md) and actual code/tests for current capabilities. Planned features are not proven by their inclusion in these rules.
- Before reporting completion state clearly whether the work is PLANNED, IMPLEMENTED, BUILT, TESTED, VERIFIED, ACCEPTED or RELEASED (see `docs/rules/ACCEPTANCE.md`).

## Mandatory engineering delivery sequence
Inspect → analyze → design → implement → self-review → preflight → atomic commit → CI verification → qualification → release. Read AI_ENGINEERING, CODE_QUALITY and TESTING for every code change; read RELEASE for publication. Shared core/security/infrastructure changes require all domain standards. For documentation-only changes apply relevant checks without intentionally triggering a build. Owner decides product scope; AI implements and reports evidence. No multi-employee process is required. Rules are normative, not evidence of automated enforcement. Convert applicable requirements into existing CI gates incrementally; never claim a prose rule is an implemented gate.
