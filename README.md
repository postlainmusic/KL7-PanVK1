# POSTLAIN LAUNCHER

**Clean rebuild baseline, 2026-12-02.** Default branch: `main`. No runnable APK source, native GPU source, build tooling or GitHub Actions workflows. This repo is ready for architecture/build design, **not** an APK compilation today.

| Directory | Purpose |
|---|---|
| [docs/rules/](docs/rules/) | Four consolidated engineering and product rule files |
| [docs/guides/](docs/guides/) | Original launcher design decisions and approved visual guidance |
| [research/gpu/](research/gpu/) | KL7 hardware, Vulkan, JM/kbase and historical experiments |
| [research/devices/](research/devices/) | Historical physical-device acceptance observations |
| [diagnostics/reports/](diagnostics/reports/) | Sanitized metadata and engineering measurements |
| [assets/branding/](assets/branding/) | Approved metallic POSTLAIN P app icon |
| [assets/design/](assets/design/) | Preserved design reference |
| [feedback/](feedback/) | Original user screenshots, video and feedback |

Start: [AGENTS.md](AGENTS.md) · [Unified rules](docs/rules/POSTLAIN_RULES.md) · [GPU history](research/gpu/KL7_DEVICE_HISTORY.md).

All old architecture status, phase plans, build experiments and migrations from `docs/history/` have been removed from the working tree at owner's request. Older Git history remains reachable; this cleanup does not purge git commits, releases, tags or modify device storage. A new Core/modules/Android/GPU build implementation requires a separate task.
