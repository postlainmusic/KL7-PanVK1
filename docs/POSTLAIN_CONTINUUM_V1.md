# POSTLAIN CONTINUUM V1

## Real deployed components

- Default GitHub branch: `postlain-console-v4`; build/publish: existing `.github/workflows/postlain-build.yml`, no new branches or permanent temporary workflows.
- Latest release: `console-dev`, assets `POSTLAIN-Console.apk`, SHA-256, and `latest.json`. Version code increases per GitHub workflow run. Stable debug signing material exists in the current repository; **do not confuse the CI-debug signing setup with a protected production signing key**.
- Cloudflare Worker `postlain-continuum` at `https://postlain-continuum.postlain-music.workers.dev`. Provides GET `/health`, `/v1/signal`, `/v1/release`, and `/v1/firmware`.
- Cloudflare KV `POSTLAIN_FIRMWARE_V1` bound as `FIRMWARE` to that Worker. The only current config key is `firmware-developer`, with `schema`, monotonically increasing `generation`, `channel=developer`, `animation_enabled` Boolean, and `apply=on_idle`.
- Firmware signing uses ECDSA P-256 with SHA-256. Cloudflare Worker secret `FIRMWARE_SIGNING_PKCS8` holds the private key; the Android APK pins only its public X.509 SubjectPublicKeyInfo. Worker validates the declarative config against an explicit allow-list, signs the exact JSON bytes, and returns an envelope containing Base64 payload + DER signature. Android verifies signature **before** parsing or storing.
- Android `PostlainFirmware.java` atomically writes signed envelopes to app-private A/B files. Activates a new generation when in the launcher and no player is active, retains previous slot, and rolls back after repeated startup failures before health confirmation. Remote firmware contains **no executable code**.
- The first dynamic firmware flag is `animation_enabled`. It can temporarily suppress expensive native glass motion while preserving user's local Reduce Motion preference. Layout, full screens, playback engines and Java/C++ code remain native and cannot be hot-updated.
- Native updater `PostlainUpdater.java` polls Cloudflare release metadata while app foreground (2-minute window), falls back to GitHub direct metadata, verifies exact GitHub APK URL, SHA-256, package name, increasing versionCode, and equality of installed/downloaded signing certificates. Verified APK is stored in scoped app storage.
- Update UI `PostlainUpdateDialog.showAuto` is full-screen, focus-blocking, without per-release confirmation. When game or playback is active the updater defers. The operating system may still demand installation consent. The code requests the Android API 31+ `USER_ACTION_NOT_REQUIRED` option and declares `UPDATE_PACKAGES_WITHOUT_USER_ACTION`.
- Two-way Diagnostics reports `ota`, `firmware_generation`, and `firmware_status` in UI snapshots; GitHub Issues remain the inspection channel. Repeated checks use local cooldown and avoid maintaining a foreground service.

## Security and deployment notes

1. Verify Cloudflare Worker version, KV and secret bindings independently; no private key appears in the repository or app.
2. Each Cloudflare firmware config change **must increment `generation`**. Do not store executable code in firmware. To disable motion, change only the `animation_enabled` Boolean and increment generation.
3. Do not publish firmware requiring newer native APIs without adding compatibility checks to the signed schema.
4. The current firmware runtime handles a bounded declarative flag only. Advanced dynamic layouts, content-addressed asset packs, R2 delivery, binary delta APK, WebSocket real-time wakeups, visual testing, release promotion, and production code-signing hardening are **not implemented yet**.
5. No root access is needed for the above. Silent APK install is conditional on Android platform rules, installer ownership, target SDK and permissions; a system consent screen remains a possible outcome.
6. The Cloudflare release gateway is read-only over GitHub Releases. APK is downloaded directly from the canonical GitHub URL and verified on-device, so no large R2 storage or unnecessary backend duplication is required for this stage.
7. Cloudflare Worker source changes are deployed with the Cloudflare connector; changes to `services/continuum-worker/src/index.js` alone do not automatically redeploy from GitHub yet. Setting up GitHub OIDC release-publish automation is a separate hardening task.
8. The firmware A/B rollback covers signed remote *configuration*, not a native APK downgrade. Native recovery needs a higher versionCode release or Android installer.
9. No physical TECNO KL7 validation can be claimed until this exact APK is installed and Diagnostics shows OTA + firmware state.

## Production signing risk (blocking for public distribution)

**The current repository is public and bundles a CI/debug APK signing keystore plus its password.** The signature-match check blocks accidental mismatches but is **not production-grade authentication**: anyone who obtains that development key can create an APK with a matching signing certificate. The native updater additionally pins the exact GitHub release download URL and expected SHA-256 from its release manifest; those checks do not transform a published development signing key into a private production secret.

Before public distribution, rotate to a securely-held release signing identity and plan Android-compatible certificate lineage migration, or ship a separate new application ID with an explicit data migration strategy. Do not simply switch signing keys on the existing package without testing install compatibility, or existing devices may reject updates. This remains a separate **production release blocker**.

### Live Cloudflare quality gate

The existing GitHub build workflow includes `ci/check_continuum_gateway.py` after release publication, verifying actual /health, /v1/release, /v1/signal, /v1/firmware and the firmware's ECDSA signature using the public key. This is an integration smoke test, not physical Android installation evidence.

## Universal distribution V2 (Windows transition)
- Android continues using the existing verified APK channel; /v2/android/developer/release and /signal are compatibility aliases over its V1 implementation.
- Windows uses /v2/windows-x64/developer/latest.properties then immutable run/attempt files in R2. The pointer is untrusted routing metadata; the manifest and bundle are verified against the pinned GitHub workflow identity before use. Installer SHA-256 must match.
- GitHub Actions publishes the three Windows files to a dedicated private R2 bucket via short-lived GitHub OIDC tokens; the Worker pins repository ID, branch, workflow, issuer, audience, hosted runner, run number and commit. No long-lived publish credential is in the repository. The pointer is advanced only after all files exist and metadata matches, with compare-and-swap. GitHub Release is a legacy compatibility mirror.
- Build 31 and other pre-V2 installs cannot discover R2; install a verified V2 transition EXE once if the legacy release remains blocked. No downgrade/unsigned install is allowed. Android R2 migration requires a separate signed APK transport and transition; iOS/macOS/Linux are not implemented.
