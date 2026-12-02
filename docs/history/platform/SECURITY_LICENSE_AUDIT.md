# GEN01 Phase 01 · Security, Privacy & License Findings

**Partial risk review, not penetration-test results, legal clearance or SBOM certification.** Inspection based on real GitHub source and Cloudflare binding metadata.

| ID | Priority | Verified risk / Rủi ro | Exit evidence |
| --- | --- | --- | --- |
| S-01 | P0 | APK dev signing key/password embedded in publicly readable repository, `app/ci-debug.keystore.b64` and `app/build.gradle.kts`, issue [#6](https://github.com/postlainmusic/KL7-PanVK1/issues/6) | Privately managed production signing, verified safe upgrade or package/data migration |
| S-02 | P0 | Build compiles but GitHub Release publication denied, [#11](https://github.com/postlainmusic/KL7-PanVK1/issues/11) | Effective token authorization fixed; exact artifact target/hash independently verified |
| S-03 | P1 | Android background restart after package install unreliable, user feedback [#7](https://github.com/postlainmusic/KL7-PanVK1/issues/7) | Real KL7 post-update recovery test |
| S-04 | P1 | Remote diagnostics has GitHub token and KV pairing state | Least-privilege GitHub token, consent, TTL/redaction/replay/rate-limit tests |
| S-05 | P1 | LINGUA/firmware signing data keys need planned rotation and anti-rollback tests | Key rollover procedure; rejection of tampering/replay tested |
| S-06 | P1 | Declared Android capabilities differ from effective granted and runtime permissions | Explicit read-only capability provenance and test matrix |
| S-07 | P1 | Privacy policy/retention/consent for analytics, diagnostics and optional sync not fully formalized | Data map, deletion/retention, opt-in and authenticated uploads |
| S-08 | P1 | Upstream GPU and native media licensing obligations for hybrid commercial product incomplete | SPDX at source/binary/linkage level, actual resolved dependencies, notices and legal review |

## Initial dependency / license inventory

Observed license files: `licenses/Apache-2.0`, `licenses/BSL-1.0`, `licenses/GPL-1.0-or-later`, `licenses/GPL-2.0-only`, `licenses/MIT`, `licenses/SGI-B-2.0`, `licenses/exceptions/Linux-Syscall-Note`, `src/imgui/LICENSE.txt` and `src/vulkan/screenshot-layer/LICENSE.txt`. **Presence is not proof that any given component has that license.**

Declared Android dependencies include `androidx.documentfile:documentfile:1.1.0`, Media3 1.5.1, Room 2.8.5 and `org.videolan.android:libvlc-all:3.6.5`. Gradle transitive license obligations and native VLC distribution/licensing must be audited against **actual resolved artifacts**. Mesa-derived source is extensive and cannot all be relicensed proprietary merely because the repo is POSTLAIN branded.

## Actual packaged native libraries (development APK)

Inspected **existing** compiled development APK artifact from [run 46332255540](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46332255540), SHA-256 `615d29f40d5043b300b5d68693cfcad4e70a8de48dcc4610651785ebb5419c76`, **not** a new physical installation. ZIP entry inventory shows **seven** `arm64-v8a` ELF libraries:

| Bundled library | Approx. uncompressed size | Distribution/licensing review |
| --- | ---: | --- |
| `libvlc.so` | 41.09 MiB | LibVLC source/linkage/notices; verify LGPL/GPL obligations from actual artifact |
| `libvulkan_panfrost.so` | 19.25 MiB | Mesa/PanVK source provenance, applicable license headers and build options |
| `libc++_shared.so` | 1.20 MiB | Android NDK C++ runtime redistribution |
| `libkl7probe.so` | 1.18 MiB | POSTLAIN JNI native source + bundled third-party linkage |
| `libdrm.so` | 0.09 MiB | DRM userspace library license and native linkage |
| `libvlcjni.so` | 0.09 MiB | JNI adapter to LibVLC |
| `libhardware.so` | very small | Android compatibility/stub library provenance and correct licensing |

Total native uncompressed bytes: **65,965,960**; all seven under `lib/arm64-v8a/`. These values do not equal compressed APK footprint and do not certify runtime usage. Native GPU/codec dependencies must be isolated in platform-specific packaging; do not ship them blindly in Windows/macOS/iOS product artifacts.

**Licensing clearance is still OPEN.** Enumerating library names is not proof of source license obligations or compliance.

## Required follow-up

- Generate SBOM (SPDX or CycloneDX) from resolved build outputs and compiled native library manifests.
- Scan source SPDX headers, per-file license and ownership of POSTLAIN code/assets; produce `THIRD_PARTY_NOTICES` before commercial distribution.
- Review file upload/diagnostics request paths for tokens, logs, local-user content, excessive access, consent and retention.
- Preserve no-root security model; no fake silent installs or privilege escalation.
- Do **not** rotate existing APK signing keys or server secrets blindly; preserve data/OTA compatibility.
- Mark paid/stable releases **BLOCKED** until S-01, S-08 and relevant privacy gates are satisfied.
