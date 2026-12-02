# GEN01 Phase 01 · Risk Register / Sổ rủi ro

| Risk | Priority | Evidenced problem / Vấn đề | Owner action / Điều kiện đóng |
| --- | --- | --- | --- |
| R-01 | P0 | Public debug APK signing identity and password in GitHub | [#6](https://github.com/postlainmusic/KL7-PanVK1/issues/6): protected production signing + safe in-place migration |
| R-02 | P0 | Latest APK compiled, but GitHub Release update rejected | [#11](https://github.com/postlainmusic/KL7-PanVK1/issues/11): resolve effective workflow token perms, verify correct tag and SHA |
| R-03 | P0 | Device measurements and upgrade acceptance not reproducible from CI | Obtain real TECNO KL7 logs, user-initiated test per [device guide](DEVICE_BASELINE_GUIDE.md) |
| R-04 | P1 | ConsoleHost binds Android UI, lifecycle, state and JNI | Phase 02 contracts + incremental Activity adapter extraction |
| R-05 | P1 | AndroidX/VLC/Mesa license obligations not fully mapped to distributed binaries | Resolved dependency inventory, native linkage and SPDX/SBOM review |
| R-06 | P1 | Android OTA background return-to-foreground not reliable | Physical post-install test in issue [#7](https://github.com/postlainmusic/KL7-PanVK1/issues/7) |
| R-07 | P1 | Signed catalog/firmware keys need a rotation policy | Rotation, revocation, downgrade and data schema acceptance tests |
| R-08 | P1 | Diagnostic cloud service stores device pairing state and has GitHub access | Scoped token, TTL, privacy/consent, replay and retention audit |
| R-09 | P1 | Platform-neutral Java source does not guarantee a stable multi-OS ABI | Phase 03 actual Windows proof and interop/packaging benchmark |
| R-10 | P2 | Project README reflects experimental GPU history, not present launcher architecture | Update primary project documentation after migration gates and baseline approvals |
| R-11 | P2 | Massive Mesa upstream tree can dominate CI/cache costs | Keep PanVK native caching and APK pipeline separate from UI/platform checks |

## Exit policy

No hard-risk closure without evidence. **Phase 01 inventory is source-level complete when documented**, but **GEN01 Phase 01 milestone acceptance remains open** pending the exact gates in `PHASE_01_STATUS.md`. Auditing a blocker is not fixing it.

## Ownership and scope

POSTLAIN code can be refactored on default branch. Mesa upstream policy/third-party files remain separately governed. Cloudflare services are only inventoried in this phase; no secret, deployment or billing change is authorized by mere documentation.
