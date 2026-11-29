# POSTLAIN REPOSITORY OPERATING RULES

**READ FIRST.** This file applies to all POSTLAIN Launcher / KL7 development and maintenance in this repository. Read it at the start of each task, alongside applicable upstream license and contribution requirements.

## Branch discipline (mandatory)
- **Single active development branch:** work directly on the repository default branch, currently `postlain-console-v4`. Do not create feature, experiment, fix, release, or temporary branches during normal POSTLAIN work.
- Use focused commits on the default branch. Keep the project modular and make small, locally scoped changes; do not create branches just to organize work.
- If an old branch is completely merged and no longer needed, delete it. Before deleting any other branch, compare unique commits, pending pull requests and useful files; preserve any unmerged work instead of silently discarding it.
- Do not force-push or rewrite the default branch merely to clean up branches. Do not treat a diverged branch as safe to delete without review.

## Workflow lifecycle (mandatory, priority rule)
- Creating one-time GitHub Actions workflows is explicitly allowed whenever useful. There is no ban on creating temporary workflows.
- Preserve permanent/reusable workflows, especially the existing APK build and release workflows. Reuse their caching and incremental build behavior; never delete them merely because a run finishes.
- Every workflow created solely for a one-time task MUST have its YAML file deleted from `.github/workflows/` after use, once execution has ended and required results, logs and artifacts have been verified and retained. This applies to temporary diagnostic, test, migration, maintenance and dispatch workflows, including failed or cancelled runs once no retry is needed.
- Cleanup is mandatory, not optional. Do not leave one-shot YAML files behind. Verify their removal before closing the task; if still running or needed for a retry, explicitly report the outstanding cleanup.
- Deleting temporary YAML is not a request to delete run history, logs or artifacts.
- This rule supersedes any previous interpretation that one-time workflows must not be created.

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
