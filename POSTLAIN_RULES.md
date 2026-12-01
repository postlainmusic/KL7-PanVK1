# POSTLAIN REPOSITORY OPERATING RULES

**REQUIRED READING.** Read this file in full before inspecting, editing, or automating any work in this repository. This also applies to read-only work. The root `AGENTS.md` points here. Applicable upstream license and contribution requirements still apply.

## Branch discipline (mandatory)
- **Only branch:** `postlain-console-v4` is the permanent default and the only permitted development branch. Never create or recreate a branch locally or remotely. This includes feature, fix, release, experiment, automation, temporary, and recovery branches.
- Put authorized changes on `postlain-console-v4` with focused, fast-forward commits. Reconcile concurrent work on the existing branch before publishing.
- Never delete, rename, force-push, or rewrite `postlain-console-v4`. Keep the GitHub default branch set to this exact name.
- If a legacy branch appears, check its PR status, commit history, and file changes before requesting its removal. Integrate useful unmerged changes on `postlain-console-v4` first. Squash-merged branches can be removed once their merged commits and resulting changes are verified on the default branch.
- GitHub enforcement requires an active branch ruleset restricting creation on all branch refs and a separate ruleset blocking deletion and non-fast-forward updates on `postlain-console-v4`. Normal fast-forward updates to the default branch must remain available.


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
