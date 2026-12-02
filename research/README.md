# POSTLAIN preserved research and design resources

Launcher rebuild baseline: retain project rules, architecture/design documentation, GPU experiments, device diagnostics, and user-provided feedback; discard old code and CI build infrastructure.

Protected material in the cleaned branch:
- AGENTS.md, CLAUDE.md, GEMINI.md, POSTLAIN_RULES.md, CODEOWNERS, docs/rules/
- docs/architecture/, docs/core-pro-plus/, docs/foundation/, docs/platform/, docs/home/ and other POSTLAIN-specific docs
- docs/KL7-*.md, docs/panvk-kbase.md, docs/kbase-*.md, docs/engineering/reports/, docs/ota/
- research/gpu/KL7_DEVICE_HISTORY.md
- diagnostics/reports/ and feedback/
- appicon/appicon.png and design guides

Historical starting branch was postlain-console-v4 at ceb6fd27ddfb051930ce78fbafde9dbfe92e0749, before the cleanup. Secondary branch was ci/kotlin-android-migration at 59c69c0cd16820b1e19cfcbe9663c5201b4edb7d.

This preservation inventory does not assert that all historical machine data existed in the repo, or that backup_launcher is complete. Do not automatically restore obsolete GPU build source from Git history.
