# POSTLAIN CORE PRO+ · Security and recovery baseline

**This is a threat model / issue register, NOT a production security certification.**

- Public source currently includes app/ci-debug.keystore.b64 and its hardcoded development signing passphrase in app/build.gradle.kts. Anyone with access to that public key may sign APKs with the same developer certificate. Production distribution is **BLOCKED** (issue #6).
- A key swap for an already installed Android package can break in-place OTA. Production migration must use validated certificate lineage where supported or a separately identified app/package with an explicit, tested user-data migration. Do not silently delete/rotate developer signing materials.
- Native updater must validate source URL, SHA-256, version/package identity and installed signing cert. Dev key trust is insufficient for production independently of checksums.
- Only verified, bounded, versioned and allowlisted declarative firmware JSON may be applied from Cloudflare. No remote JavaScript/DEX/native executable payloads. A/B firmware rollback is **not** APK rollback.
- Least privilege: no root, no unrestricted process control, no Accessibility/overlay usage without a user-facing purpose and explicit opt-in.
- Never log access tokens, private keys, chat content or user file contents in diagnostics. Make pairing/telemetry opt-in in production with redacted snapshots and retention policy.
- Crash handling should preserve process-death traces and offer safe-mode boot on repeated crashes; do not enable it before a durable, tested state machine exists.
- CI requirements: source/contract checks, dependency vulnerability review, secret scanning, release attestations and protected signing setup. Keep any one-shot CI workflows temporary per POSTLAIN_RULES.md.

## Phase 04 exit gate

A protected production identity with OTA-compatible migration plan, recovery and fault-injection tests, confidential diagnostics, versioned persistence contracts, and physical KL7 installation/relaunch evidence. This remains **OPEN**.
