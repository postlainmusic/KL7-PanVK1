# Automation component rules

Owns read-only repository architecture checks. The current dependency guard checks literal C/C++ includes rooted at PAMA component directories. It never changes the working tree, resolves dependency packages, starts a build, accesses the network or creates a workflow.

- Operates offline using Python standard library.
- Scope only true source files, exclude driver_build_only, tests, generated/build folders and non-product research.
- Fail on unsupported cross-layer imports and confirmed component cycles; expose incomplete coverage instead of calling checks comprehensive.
- Tests live in tests/engineering_quality; verify legitimate imports, illegal upward imports, cycles and empty source trees.
- This script is a developer tool, not a production Controller or automated CI gate until separately approved.

## Repository Intelligence (developer-only)
- `repository_intelligence.py` reuses the existing dependency guard, supplies bounded AI context navigation, changed-file naming/ABI version checks, and optional managed PHD inventories.
- Default check is read-only. Only explicit `--sync-docs` modifies the marked inventory section of existing PHD maps. Never rewrite human descriptions, create missing components, or silently edit Git history.
- Compare ABI against `--base` only when a local Git base exists. Contract text/version checks are not binary ABI proof. No assertion of independent module versioning or a complete compiler/build DAG.
- Emit truthful warnings for unchecked areas. Do not run a build, CI, create a workflow, access the network or report fabricated coverage.

## Mandatory documentation consistency gate
- For a complete POSTLAIN checkout, infer the three static Core targets plus the independently approved Experience Kernel, Technology Bridge and Composition runtime targets and registered CTests from root/component CMake, and declared public ABI versions from headers.
- The index and root PHD contain explicitly marked, source-derived fact blocks. Missing or stale blocks fail the read-only check. An explicit `--sync-docs` updates only these blocks and existing managed inventories.
- Standalone small fixtures skip source-fact checks when the full expected project files are absent; a complete checkout with unreadable versions or missing expected libraries fails.
- Read-only mode must never mutate any files. The gate proves metadata alignment, not build success, ABI binary layout, device qualification or a comprehensive CMake graph.
\n## Owner-approved selective native CI (2026-12-05)\n`ci_plan.py` computes conservative downstream verification scope from changed paths, and reads registered CTest executable names from the component CMake files. Unknown inputs trigger full native qualification. The single permanent `build_apk.yml` workflow is explicitly authorized; APK is manual-only and currently targets the existing KL7 diagnostic fixture, not the retired Launcher. Cache is opportunistic, never proof of a persistent signed binary registry.\n