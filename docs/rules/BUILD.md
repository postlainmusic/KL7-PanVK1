# POSTLAIN GitHub, Build and CI/CD Rules

Status: mandatory operating protocol, reflecting existing root rules as of 2026-12-01.

## Repository and change discipline
- Sole development/default branch: `postlain-console-v4`. Do not create, recreate, rename, delete or force-push branches. Preserve commit ancestry and fast-forward only.
- Before any edit, inspect `AGENTS.md`, `POSTLAIN_RULES.md`, touched code, feedback/issues, recent commits and relevant workflows. Resolve root causes, not surface symptoms.
- Use one focused commit per coherent feature/change set, not a stream of test-only commits; avoid mixing unrelated features. Preserve the required `Generated-by: LLM` trailer where applicable.
- Review every unmerged or unreviewed artifact before removing. Do not delete source files, issues or feedback merely for cleanliness. Close issues only with verified resolution and evidence.
- Preserve existing identity, working features, module contracts and caches. Do not refactor wholesale when an incremental safe change works.
- Never report implementation, a green workflow, published artifact or manual on-device operation as interchangeable milestones.

## Workflow contract
Keep exactly these two permanent workflow files by default:
- `(ANDROID) POSTLAIN`: `.github/workflows/postlain-build.yml`, main APK + selective Android module jobs.
- `(GPU) POSTLAIN`: `.github/workflows/postlain-gpu-driver.yml`, standalone native driver pipeline.

When necessary, a scoped test-only `temp-<purpose>.yml` or `.yaml` workflow may be added on the default branch. Use minimal permissions, no schedule or publication, retry the same workflow on failure, preserve PASS evidence, and delete the file immediately after PASS before the next regular build or task completion. Report blocked cleanup. No temporary branches.

Prefix workflow/run/job display names with their respective platform labels. The PC product/CI path was retired by explicit owner direction. Keep only platform-neutral contracts for future platforms.

## Before a build
Read in full: `AGENTS.md`, `POSTLAIN_RULES.md`, the workflow being used and `.github/actions/postlain-panvk/action.yml` for Android/GPU builds. Preserve signing, build-number offset, release behavior, caches and artifacts.
- Do change detection and build only affected components when safe. Avoid redundant jobs and repeated commits. Concurrency should supersede stale runs where configured.
- Run relevant tests before publish: contracts, static checks, license/security gates, ABI/API guards, driver qualification and regression.
- Preserve APK-only default release focus. Driver/module artifacts can be generated as distinct module deliverables and do not imply separate Windows releases.
- Do not produce dev-signed APK with production tags. No publicly exposed development key may be treated as production signing identity.
- Verify output names, hashes, signatures, release URLs and update manifest links. Provide the verified direct APK or Actions artifact URL when asked; never invent links.
- No claim that a green CI build proves installation, playback, controller usability or GTA V execution on a real TECNO KL7.

## Delivery cleanup
1. Verify current default branch includes intended commit; no silent overwrite of concurrent changes.
2. Confirm precisely the established two permanent workflows remain after successful temporary-test cleanup and only the requested CI ran.
3. Inspect outstanding PRs, failures and Issues for relevant regressions. Retain uniquely necessary artifacts.
4. Report exactly: changed files, commit SHA, build/test result, artifact, device-test gaps, known risks and next required validation.
5. Documentation-only changes should not intentionally trigger APK/build jobs unless workflow path filters require it.
