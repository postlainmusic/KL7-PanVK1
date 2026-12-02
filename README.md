# POSTLAIN LAUNCHER

**Status (2026-12-02):** clean repository containing requirements, original assets, feedback, diagnostics and retained device research. No runnable Android APK or native GPU driver build system yet.

| Path | Role |
|---|---|
| [AGENTS.md](AGENTS.md) | Short ChatGPT work guide |
| [docs/rules/](docs/rules/) | Launcher engineering, product and security requirements |
| [docs/guides/](docs/guides/) | Approved original UI and launcher design references |
| [assets/branding/](assets/branding/) | Original metallic P app icon |
| [assets/design/](assets/design/) | Historical design reference |
| [diagnostics/](diagnostics/) | Sanitized metadata and engineering observations |
| [feedback/](feedback/) | Original screenshots and video |
| [driver_build_only/](driver_build_only/) | **Isolated KL7 driver research, future GPU build scope and driver rules** |

The driver folder is separate from launcher build, update and release logic. It currently holds research rather than executable source; mere folder separation does not prove build isolation until future CI dependencies are configured and measured.

[Engineering rules](docs/rules/POSTLAIN_RULES.md) · [Driver-only rules](driver_build_only/RULES.md) · [Device research](driver_build_only/research/gpu/KL7_DEVICE_HISTORY.md).

Historical documents were removed from the working tree by owner decision. Git history and releases/tags are separate; the repo cleanup has not altered personal phone data or the separate backup repository.
