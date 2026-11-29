# POSTLAIN REPOSITORY OPERATING RULES

**READ FIRST.** This file applies to all POSTLAIN Launcher / KL7 development and maintenance in this repository. Read it at the start of each task, alongside applicable upstream license and contribution requirements.

## Branch discipline (mandatory)
- **Single active development branch:** work directly on the repository default branch, currently `postlain-console-v4`. Do not create feature, experiment, fix, release, or temporary branches during normal POSTLAIN work.
- Use focused commits on the default branch. Keep the project modular and make small, locally scoped changes; do not create branches just to organize work.
- If an old branch is completely merged and no longer needed, delete it. Before deleting any other branch, compare unique commits, pending pull requests and useful files; preserve any unmerged work instead of silently discarding it.
- Do not force-push or rewrite the default branch merely to clean up branches. Do not treat a diverged branch as safe to delete without review.

## Workflow hygiene (mandatory)
- Prefer the existing permanent POSTLAIN APK build workflow; reuse its caching and incremental build behavior.
- Avoid creating a GitHub Actions workflow for a single run when an existing reusable workflow can do the job.
- If a one-time workflow is genuinely needed, **delete its YAML file from `.github/workflows/` after the run completes** and its results, logs and required artifacts have been checked and retained appropriately.
- Keep reusable CI workflows only when they serve ongoing needs. Do not leave obsolete dispatch workflows or duplicate APK builders in the repository.
- Do not confuse deleting a workflow YAML with deleting GitHub's run history; completed runs/artifacts have their own retention behavior.

## Change delivery and verification
- Prefer direct commits to the default branch. Before editing, inspect current code, `feedback/` (if relevant), workflows and recent commits.
- Build and verify what is actually possible. Clearly distinguish source changes, workflow execution, APK generation, and testing on a physical TECNO KL7.
- Keep existing POSTLAIN UI and its consistent cinematic console interaction style. For CINEMA, prioritize just **YouTube** and **Local**; Netflix-style discovery, Sony-inspired console navigation, and accessible official YouTube controls.
- Do not remove unreviewed feedback or source files. Preserve upstream Mesa source requirements and their policies. AI-generated changes must keep the existing `Generated-by: LLM` commit trailer where applicable.

## Required end-of-task cleanup
1. Confirm default branch contains the finished commits.
2. Confirm no temporary one-shot workflow YAML is left behind.
3. Review repository branches, PRs and incomplete builds. Delete only confidently redundant branches.
4. Report any branch or workflow retained because it contains unique work or is still in use.
