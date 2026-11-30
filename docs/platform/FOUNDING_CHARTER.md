# POSTLAIN PLATFORM · Founding Charter v1.0

Approved direction / Định hướng do chủ dự án thống nhất, 2026-11-30.

| ID | Principle | Owner decision / Quyết định |
| --- | --- | --- |
| PA-01 | Ecosystem First | Comprehensive software ecosystem / Hệ sinh thái phần mềm toàn diện |
| PA-02 | Deep Integration | Integrate as deeply as **device, user consent and OS rules legally allow**; optional advanced capabilities |
| PA-03 | Adaptive Experience | Consistent POSTLAIN brand, layouts adapt to device and input / Cùng nhận diện, thích ứng |
| PA-04 | Platform Order | Android → Windows → macOS → iOS → Linux → Web |
| PA-05 | Evolutionary Migration | Incremental extraction; replace only proven unsuitable code / Chuyển đổi từng phần |
| PA-06 | Own the Core | Own shared core, reuse vetted specialist dependencies and comply with licenses |
| PA-07 | Unified Products | One platform and multiple integrated products / Một lõi, nhiều sản phẩm |
| PA-08 | Offline First | Local essential features without login; sync/account optional |
| PA-09 | Trial Then Paid | Try before purchase; licensing must handle offline and platform differences |
| PA-10 | Hybrid Source | Explicit open/proprietary boundary; no re-licensing third-party code |
| PA-11 | Delivery First | Fastest usable vertical slices **without waiving hard security, data-loss or OS-policy gates** |
| PA-12 | Autonomous Engineering | Self-directed technical implementation within approved scope; escalate irreversible changes, new spend and unavailable real-device evidence |

## Long-term gameplay goal / Giấc mơ gaming

**One library, many feasible runtimes**: native Android/PC/console builds where authorized, compatibility layers, translation, emulation and remote play. Detect device capability and game compatibility; choose a supported execution route. A legal game copy alone does **not** imply arbitrary PC/console binaries can be automatically compiled to Android. Genuine native ports may require source code, authorization and substantial engineering. DRM circumvention, proprietary BIOS/firmware distribution and infringing copyrighted game downloads are not platform goals.

POSTLAIN Universal Gaming, on-device porting research and Launcher OS are future product generations **after Launcher/Console stability**; they are not GEN01 Phase 01 deliverables. On Android, HOME launcher integration is possible with user selection; a true custom OS distribution is a separate AOSP/OEM/hardware project.

## Architectural invariants / Bất biến

1. Domain logic depends inward on contracts, never directly on `android.*` or platform UI.
2. Platform adapters implement capability/permission/runtime evidence and report restricted or unknown honestly.
3. Offline startup and Library work without Cloudflare.
4. API contracts, migration formats and security protocols are versioned.
5. Preserve Android package ID, data, installed APK upgrade compatibility and original POSTLAIN 'P' logo silhouette.
6. Cloudflare may distribute **signed data**; executable/APK updates follow the actual platform installer/signing rules.
7. GPU drivers are isolated optional backends, not a platform-wide dependency.
8. Keep existing Git branch discipline, tests, cache and single Android package builder.
9. No commercial release with publicly exposed development signing identity.
10. Phase completion requires evidence, not merely commits or documentation.

## Autonomous work boundary

Engineers can refactor and test within these constraints without repeat approval. Owner/device participation is necessary for physically verifying UX, paid services, signing-certificate migration or irreversible changes. Cloudflare secrets are referenced by binding **name only**, never content.
