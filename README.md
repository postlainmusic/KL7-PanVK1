# POSTLAIN LAUNCHER

**Status (2026-12-03):** documentation-only baseline. No runnable Android APK or native GPU driver build system yet.

| Path | Role |
|---|---|
| [Agent Rules](docs/rules/AGENT_RULES.md) | Instructions for AI agents working on this repo |
| [Project Rules](docs/rules/PROJECT_RULES.md) | Project-wide requirements and safety boundaries |
| [docs/guides/](docs/guides/) | Preserved design references and historical observations |
| [assets/branding/](assets/branding/) | Original metallic P app icon |
| [assets/design/](assets/design/) | Historical design reference |
| [diagnostics/](diagnostics/) | Sanitized diagnostic metadata |
| [feedback/](feedback/) | Original screenshots and video |
| [driver_build_only/](driver_build_only/) | Isolated KL7 GPU/driver research; no launcher APK dependency |

Before a coding task, agents read the two active rule files. New components will have their own `COMPONENT_RULES.md` only after the component is actually created and its scope agreed. A future `PHD.md` describes each directory's contents and a root `PLOG.md` records completed changes; these are documentation conventions, not extra rule sets.

This repository has no Android source or GitHub Actions build workflow. Its current research and user assets are retained unchanged. Older deleted content remains available through Git history. Folder separation alone does not establish independent build caching.
