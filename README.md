# POSTLAIN LAUNCHER

**Active target:** Android ARM64 non-root, TECNO KL7 Mali-G57 MC2. **Branch:** `postlain-console-v4`. No first-party PC product or Windows CI; portable Java 17 platform contracts remain for future expansion.

[Android Actions](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-build.yml) · [GPU Actions](https://github.com/postlainmusic/KL7-PanVK1/actions/workflows/postlain-gpu-driver.yml) · [Releases](https://github.com/postlainmusic/KL7-PanVK1/releases)

## Navigate the monorepo

| Domain | Current source |
| --- | --- |
| Android APK and features | [kl7-gpu-system-app](kl7-gpu-system-app/) |
| Shared portable core and UI contracts | [platform/core](platform/core/), [platform/experience](platform/experience/) |
| Native driver (upstream Mesa) | [src/panfrost](src/panfrost/), [meson.build](meson.build) |
| Cloud / CONTINUUM / diagnostics | [services](services/), [cloudflare](cloudflare/) |
| Design identity | [design-system](design-system/), [appicon](appicon/) |
| Build, analyzer, checks | [ci](ci/), [tests](tests/), [tools](tools/) |
| Repository ownership/dependencies | [REPOSITORY_MAP.md](docs/architecture/REPOSITORY_MAP.md) |
| Mandatory AI rules | [AGENTS.md](AGENTS.md), [POSTLAIN_RULES.md](POSTLAIN_RULES.md) |
| Device logs index | [diagnostics/reports/latest.json](diagnostics/reports/latest.json), [guide](diagnostics/reports/README.md) |

Before any work, inspect recent [GitHub diagnostic Issues](https://github.com/postlainmusic/KL7-PanVK1/issues?q=is%3Aissue+POSTLAIN+DIAG) and the reports index. Empty reports are **not** physical-device acceptance.

Architecture audit: `python3 ci/verify_repo_structure.py` and `python3 tools/repo_intelligence.py --out /tmp/postlain-inventory.json`.

Mesa is a third-party tree: bulk-moving its Windows-internal support files would risk Android PanVK compilation. The POSTLAIN PC proof, installer and workflow are removed. A passing APK/driver build is not evidence of GTA V gameplay. See [modular status](docs/modular/POSTLAIN_MODULAR_PLATFORM_STATUS.md).
