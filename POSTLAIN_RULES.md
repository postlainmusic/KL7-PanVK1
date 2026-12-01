# POSTLAIN REPOSITORY OPERATING RULES

**REQUIRED READING.** Read this file in full before inspecting, editing, or automating any work in this repository. This also applies to read-only work. The root `AGENTS.md` points here. Applicable upstream license and contribution requirements still apply.

## Branch discipline (mandatory)
- **Only branch:** `postlain-console-v4` is the permanent default and the only permitted development branch. Never create or recreate a branch locally or remotely. This includes feature, fix, release, experiment, automation, temporary, and recovery branches.
- Put authorized changes on `postlain-console-v4` with focused, fast-forward commits. Reconcile concurrent work on the existing branch before publishing.
- Never delete, rename, force-push, or rewrite `postlain-console-v4`. Keep the GitHub default branch set to this exact name.
- If a legacy branch appears, check its PR status, commit history, and file changes before requesting its removal. Integrate useful unmerged changes on `postlain-console-v4` first. Squash-merged branches can be removed once their merged commits and resulting changes are verified on the default branch.
- GitHub enforcement requires an active branch ruleset restricting creation on all branch refs and a separate ruleset blocking deletion and non-fast-forward updates on `postlain-console-v4`. Normal fast-forward updates to the default branch must remain available.


## Build and workflow rules (mandatory)
- Before any build, test build, packaging, or publication task, people and AI agents must read `AGENTS.md`, `POSTLAIN_RULES.md`, and the relevant workflow file below in full. For Android or GPU builds, also read `.github/actions/postlain-panvk/action.yml`.
- Keep exactly three active workflow files. Put platform checks, build jobs, and release jobs in the matching file. Do not add workflows for individual checks, rollouts, or temporary jobs.
  - `(PC) POSTLAIN`: `.github/workflows/postlain-windows-poc.yml`
  - `(ANDROID) POSTLAIN`: `.github/workflows/postlain-build.yml`
  - `(GPU) POSTLAIN`: `.github/workflows/postlain-gpu-driver.yml`
- Prefix every workflow, run, and job display name with its own platform label. For manual builds use **Run workflow** on the matching Actions entry. Publication runs only on eligible pushes. The Android production-tag signing guard still applies.
- Preserve the Windows workflow path used by CONTINUUM to verify provenance. Preserve caches, signing, artifacts, and release compatibility. Do not lower the Android build-number offset.

## Change delivery and verification
- Prefer direct commits to the default branch. Before editing, inspect current code, `feedback/` (if relevant), workflows and recent commits.
- Build and verify what is actually possible. Clearly distinguish source changes, workflow execution, APK generation, and testing on a physical TECNO KL7.
- Keep existing POSTLAIN UI and its consistent cinematic console interaction style. For CINEMA, prioritize just **YouTube** and **Local**; Netflix-style discovery, Sony-inspired console navigation, and accessible official YouTube controls.
- Do not remove unreviewed feedback or source files. Preserve upstream Mesa source requirements and their policies. AI-generated changes must keep the existing `Generated-by: LLM` commit trailer where applicable.

## Required end-of-task cleanup
1. Confirm default branch contains the finished commits.
2. Confirm the repository has exactly the PC, Android, and GPU workflow files.
3. Review repository branches, PRs and incomplete builds. Delete only confidently redundant branches.
4. Report any branch or workflow retained because it contains unique work or is still in use.
