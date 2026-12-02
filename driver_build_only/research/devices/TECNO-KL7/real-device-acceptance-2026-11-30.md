# POSTLAIN CONTINUUM physical OTA validation · 2026-11-30

This file intentionally triggers the normal **POSTLAIN BUILD** workflow for a genuine
new `console-dev` APK, so an already-installed previous app can compare a higher
`versionCode` through the Cloudflare Continuum gateway. This is a developer-only
OTA test, not a production rollout or evidence of an Android installation.

## End-to-end checkpoints

1. GitHub Actions builds a higher-version APK with the existing PanVK/native caches.
2. The GitHub Release publishes the APK, digest and latest.json together.
3. Cloudflare `/v1/release` and `/v1/signal` expose the new version and SHA-256.
4. Cloudflare signed firmware config advances from generation 1 to generation 2
   (unchanged `animation_enabled=true`; this is a no-visual-change test).
5. An installed older POSTLAIN app detects the newer version, downloads it,
   checks SHA-256, package name, version and signing certificate, and requests
   Android installation when the player is idle.
6. The TECNO KL7 confirms installation or reports Android consent, and
   Diagnostics records `ota`, `firmware_generation`, and `firmware_status`.

Steps 5-6 are **pending physical-device telemetry**; CI/API successes alone must
not mark them as passed. Android may require user confirmation to install an APK.

**Security:** Existing `console-dev` APK signing key is committed in the public
repository (issue #6). Do not treat this as a production-secure OTA channel.
