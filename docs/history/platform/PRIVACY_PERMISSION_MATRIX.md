# GEN01 Phase 01 · Privacy, Permission & Capability Map

**Source-observed permissions, not current device grants.** Android Manifest and source `AndroidCapabilityProbe` inspected 2026-11-30. No user media/telemetry or account secret was read.

| Permission / capability | Declared or checked | Legitimate product purpose | Remaining risk / audit task |
| --- | --- | --- | --- |
| `INTERNET` | Declared | Optional Cloudflare updates, metadata, YouTube | Offline-first fallback and network usage minimization |
| `ACCESS_NETWORK_STATE` | Declared | Connectivity and sync budget | Do not infer availability of a cloud backend |
| `REQUEST_INSTALL_PACKAGES` | Declared | User-initiated APK installation | Requires Android user/system install flow, no silent install claim |
| `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | Declared | Conditional supported installer behavior | No guarantee of unattended install; validate API/installer eligibility |
| `POST_NOTIFICATIONS` | Declared | Optional update/status notices | Runtime consent on supported Android versions |
| HOME role | Intent filter declared, role probe present | Default phone/console launcher | Explicit OS/user selection, not automatically privileged |
| `PACKAGE_USAGE_STATS` | Capability probe checks but **not declared** in manifest | Future app usage telemetry/booster profile | Must report RESTRICTED, cannot claim granted |
| Vulkan GPU | Read-only Android feature and device probes | Detect available renderer | Feature advertisement is not driver compatibility or privileged clock control |
| SAF document tree | User-selected files/folders | Local Cinema/Library import | Only access granted locations, handle revocations and URI migration |
| Picture-in-Picture | Feature probe and manifest support | Cinema overlay | Requires proper media lifecycle and OS conditions |
| Background Activity launch | Explicit RESTRICTED status | OTA/launcher recovery | Respect Android background-start restrictions |
| Privileged GPU control | Explicit RESTRICTED status | Advanced profiles | No root or vendor privilege on KL7 app |

## Data classification / Phân loại dữ liệu

- **Local-only default:** selected apps/library, theme preferences, locale, local media URI grants, game profiles and local configuration. No account should be mandatory to access these.
- **Remote optional:** LINGUA download, Continuum manifest, Cinema YouTube search. Avoid sharing local file names unless specifically needed.
- **Sensitive optional telemetry:** device pairing IDs, diagnostics payloads, issue reports, input traces and hardware/OS fingerprint. Consent, redaction, scoped GitHub token and retention must be specified.
- **Secrets:** signing private keys, GitHub tokens, YouTube API key. Cloudflare binding names may be documented; **never export values to repo or logs**.
- **Commercial data:** licensing/account sync to be designed after owner-consent/privacy/retention architecture, not introduced in Phase 01.

## Exit acceptance

The permission list and high-level data map are documented. Actual Android grants, API behavior and post-update return-to-foreground require physical testing per [DEVICE_BASELINE_GUIDE.md](DEVICE_BASELINE_GUIDE.md). Detailed personal-data DPIA/legal compliance review is OPEN.
