# GEN01 Phase 01 · Cloudflare API Surface Review

**Static routing/control-flow inspection of repository source**. NOT a penetration test, live request replay, third-party identity audit or secret inspection. Binding types and deployment timestamps are in [CLOUDFLARE_INVENTORY.md](CLOUDFLARE_INVENTORY.md).

| Service/source | Observed routes | Auth / public posture | Source-level concern |
| --- | --- | --- | --- |
| Continuum / `services/continuum-worker/src/index.js` | GET `/health`, `/v1/firmware`, `/v1/release`, `/v1/signal` | GET read-only manifest/signal; no mutations exposed | Release mirror uses `console-dev` GitHub asset; stale manifest until publication blocker #11 resolved. Firmware signed declarative data is distinct from APK update. |
| Diagnostics / `services/diagnostics-worker/src/index.js` | GET `/health`, GET `/v1/commands`; POST `/v1/enroll`, `/v1/result`, `/v1/report` | Device bearer token + KV hash for approved operations; GitHub owner approval comment gates commands | Enrollment creates GitHub issue before device approval; require abuse/rate-limit analysis; owner command and token scopes, redaction and retention must be reviewed. |
| Cinema / `services/youtube-worker/src/index.js` | GET `/health`, `/v1/youtube/search` | Public search facade using secret YouTube API key, server-side caching | Quota/rate-limit exposure and external provider policy compliance need validation. Bound parameters include limit ≤24 and region/search sanitization. |
| LINGUA / `cloudflare/lingua/worker.mjs` | GET/HEAD `/health`, `/v1/catalogs`, `/v1/catalog/{locale}` | Public versioned signed catalogs, Ed25519 key in secret binding | Signer rotation, revocation, replay/downgrade defense and default fail-closed client tests needed. Latest live en/vi signatures attested by CI. |
| General API `postlain-api` | Unverified in current local source | Worker settings discovered, current active route/consumers not established | Review whether legacy worker is used or decommissionable, do not delete without ownership evidence. |

## HTTP and data boundary decisions

- Cloudflare is optional for local launcher startup, local Library access and theme/LINGUA defaults. API calls must fail with bounded timeouts and permit offline mode.
- Diagnostics must never upload full user logcat, game files, media, credentials or OS/device identifiers by default. Consent and retention are required before sending.
- Firmware data signing, localization pack signing and APK OS signing are **different trust roots** and cannot be substituted for one another.
- All backend endpoints need explicit version/schema and an owner of their lifetime. API gateway changes need backward-compatibility tests before rollout.
- Public API health can prove the Worker responds but cannot prove Android APK installation works.

## Follow-ups

1. Test authentication/replay/abuse for diagnostics and write privacy/TTL policy.
2. Review Cinema public quota consumption and caching.
3. Investigate whether general API is still consumed by current POSTLAIN Launcher.
4. Add contract tests for each service in GEN01 Phase 02, preserving release/OTA production during audit.
