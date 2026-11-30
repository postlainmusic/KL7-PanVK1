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
6. [Resolved Gradle dependencies / Thư viện thực tế](RESOLVED_DEPENDENCIES.md)
7. [Android baseline / Mốc Android](ANDROID_BASELINE.md)
8. [Cloudflare inventory / Dịch vụ cloud](CLOUDFLARE_INVENTORY.md)
9. [Cloudflare route audit / API cloud](CLOUDFLARE_API_AUDIT.md)
10. [Security & licensing / Bảo mật và bản quyền](SECURITY_LICENSE_AUDIT.md)
11. [Privacy & permissions / Quyền và dữ liệu](PRIVACY_PERMISSION_MATRIX.md)
12. [Migration strategy / Phương pháp chuyển đổi](MIGRATION_STRATEGY.md)
13. [Phase 01 acceptance / Trạng thái nghiệm thu](PHASE_01_STATUS.md)
14. [Device acceptance / Test KL7](DEVICE_BASELINE_GUIDE.md)
15. [Risk register / Theo dõi rủi ro](RISK_REGISTER.md)

## GEN01 Phase 02 · Universal Architecture

- [Phase 02 source implementation and acceptance status / Trạng thái triển khai](PHASE_02_STATUS.md)
- [Contract specification / Đặc tả hợp đồng nền tảng](PHASE_02_CONTRACT_SPEC.md)
- [Bilingual engineering checkpoint / Ghi chú kỹ thuật song ngữ](PHASE_02_CHECKPOINT_EN_VI.md)
- [ADR-0001: Java 17 shared core](adr/0001-universal-core-java17.md)
- [ADR-0002: Capability evidence and ports](adr/0002-capabilities-and-ports.md)
- [ADR-0003: Module DAG and versioned state](adr/0003-lifecycle-module-state.md)
- [ADR-0004: Cloud protocol and Experience contracts](adr/0004-cloud-abi-experience.md)

Run `python3 ci/verify_universal_platform.py` for the JDK-only core, mock platform, Android adapter contract fixture and live PRISM/LINGUA port tests. Run `python3 ci/verify_cloud_platform_contracts.py` for the source-level Cloudflare API boundary. The reusable `POSTLAIN UNIVERSAL ARCHITECTURE` GitHub Actions workflow tests these without building or shipping PanVK.

**Important:** Phase 02 code verification is not a physical TECNO KL7 acceptance or a Windows executable. Phase 01's production/device gates remain open.

## GEN01 Phase 03 · Technology Validation

- [Phase 03 Windows x64 POC, technology screening and acceptance evidence](PHASE_03_STATUS.md)
- [Windows POC CI run](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46354006078)
- The app image and smoke/size evidence are retained as a 14-day CI artifact. Comparative Java/Kotlin/Rust benchmarks and human Windows review remain open.

## GEN01 Phase 04 · Universal Foundation

- [Shared offline language and theme foundation](PHASE_04_STATUS.md)

## GEN01 Phase 05 · Core PRO+ Evolution

- [Shared runtime and diagnostics](PHASE_05_STATUS.md)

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
