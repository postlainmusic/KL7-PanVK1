# POSTLAIN LAUNCHER | ChatGPT instructions

**Only branch:** `main` of `postlainmusic/postlain_launcher`. Before any read/write task, read [Unified Rules](docs/rules/POSTLAIN_RULES.md) and relevant [Product/Design](docs/rules/PRODUCT_AND_DESIGN.md), [KL7 GPU/Runtime](docs/rules/GPU_RUNTIME.md), [Security/Acceptance](docs/rules/SECURITY_AND_ACCEPTANCE.md).

The current tree intentionally has only rules, research, diagnostics, feedback and original design assets. **No APK source, driver source, Gradle/Meson, executable tests or GitHub Actions workflows.** Do not claim a feature is implemented or a build is possible from this baseline. New architecture and workflows require explicit owner direction.

Keep changes on `main` with one coherent fast-forward commit and verify the new head. Never create secondary branches, rewrite history or touch `backup_launcher`.

Preserve complete historical physical-device GPU findings at `research/`, original metallic P at `assets/branding/appicon.png`, screenshots/video at `feedback/`, sanitized `diagnostics/` and all unrelated physical phone data. Never touch `/storage/emulated/0/POSTLAIN_LAUNCHER/Games/`.

Only ChatGPT-specific agent instructions are maintained. Historical design guides document approved intent, not live source. Require real tests, device measurements, signed artifacts and explicit limitations before reporting acceptance.
