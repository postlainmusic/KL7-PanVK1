# POSTLAIN PLATFORM · GEN01

**Universal Platform Migration / Chuyển đổi nền tảng đa hệ điều hành**  
Project: POSTLAIN · Repository: postlainmusic/KL7-PanVK1 · Branch: postlain-console-v4  
Audit baseline: 2026-11-30 · Git SHA: `c9ea9d952b19cd345d0be45e5469bd164d0ffa01`

This is the new platform roadmap, **not** the legacy CORE PRO+ Stage A `PHASE_01_AUDIT.md`, whose numbering remains unchanged.

## Official documents / Tài liệu chính thức

1. [Founding Charter / Hiến chương](FOUNDING_CHARTER.md)
2. [GEN01 Master Roadmap / Lộ trình](GEN01_MASTER_ROADMAP.md)
3. [Repository audit / Kiểm kê](REPOSITORY_AUDIT.md)
4. [Dependency graph / Phụ thuộc module](DEPENDENCY_GRAPH.md)
5. [Platform classification / Phân loại đa nền tảng](PLATFORM_DEPENDENCIES.md)
6. [Android baseline / Mốc Android](ANDROID_BASELINE.md)
7. [Cloudflare inventory / Dịch vụ cloud](CLOUDFLARE_INVENTORY.md)
8. [Security & licensing / Bảo mật và bản quyền](SECURITY_LICENSE_AUDIT.md)
9. [Migration strategy / Phương pháp chuyển đổi](MIGRATION_STRATEGY.md)
10. [Phase 01 acceptance / Trạng thái nghiệm thu](PHASE_01_STATUS.md)

## Repeatable audit / Kiểm thử lặp lại

Run `python3 tools/platform_audit.py --out platform-audit.json` at repository root. This is **read-only** and needs neither Android SDK nor a Mesa build. The permanent GitHub Actions workflow `postlain-platform-audit.yml` produces a 30-day JSON artifact and checks module cycles, source inventory, and important Android baseline contracts.

**Static source scanning is heuristic:** no portable-class classification alone proves a Windows/iOS binary build; license scanning is not legal clearance; source-level test PASS is not device or commercial launch PASS.

## Governance

- Preserve original Git history and default branch; obey `POSTLAIN_RULES.md`.
- Preserve Android application ID, installed data and existing usable console experience.
- No secret material in repository documents, CI output or diagnostic reports.
- Milestones: 10% accepted phases; evidence first, bilingual release notes on gate closure.
- Do not misreport overall workflow SUCCESS if APK compiled but the release step failed.
- Upstream Mesa/PanVK is a separate specialized dependency, not universal core.
