# CORE PRO+ Stage B (Phase 05–08): source checkpoint

Status: **IN DEVELOPMENT**, not 40% acceptance.

- **NEXUS**: read-only Android capability probe now distinguishes undeclared Usage Access from user-granted AppOps. No sensitive permissions added.
- **RESOURCE**: on-resume read-only thermal, memory, power, battery, validated network and metered data, with deterministic advisory policy for POSTLAIN-owned jobs. No background daemon, CPU/GPU control or Android-wide booster.
- **RESUME**: schema-versioned last console tab saved without user content. Play Store pending-install takes precedence, phone mode retains console tab.
- **CONTINUUM**: pure update-decision contracts with media, game, network and thermal gates, but existing signed APK installer, Cloudflare Worker and data-only firmware are unchanged. The gate must be integrated with the updater only after module boundary tests.
- **TESTS**: fast JVM contracts plus existing Android APK CI. Device/production signing and restart tests still open (issues #5, #6, #7, #8).
- Reference: https://developer.android.com/guide/components/activities/process-lifecycle
- Reference: https://developer.android.com/games/optimize/adpf/thermal
