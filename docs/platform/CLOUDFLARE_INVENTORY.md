# GEN01 Phase 01 · Cloudflare Service Inventory

Read-only account API inspection on 2026-11-30. **No deployed Worker, secret value, billing resource, binding or route was changed.** All listed bindings are *names and types only*.

| POSTLAIN Worker | Latest deployment UTC | Binding names/types | Responsibility |
| --- | --- | --- | --- |
| `postlain-api` | 2026-09-09 03:03 | ENVIRONMENT/plain_text; SERVICE_NAME/plain_text | General/legacy API; verify active consumers |
| `postlain-cinema-api` | 2026-11-29 19:45 | YOUTUBE_API_KEY/secret_text | YouTube/Cinema |
| `postlain-continuum` | 2026-11-29 21:15 | FIRMWARE/kv_namespace; FIRMWARE_SIGNING_PKCS8/secret_text | Signed declarative firmware/config |
| `postlain-diagnostics` | 2026-11-29 23:07 | STATE/kv_namespace; GITHUB_TOKEN/secret_text | Owner-approved diagnostics |
| `postlain-lingua` | 2026-11-30 00:56 | LINGUA_SIGNING_KEY/secret_text | Signed locale catalogs |

**No assumptions about the other account Workers** (e.g., chess or music APIs). Their secrets and resources are outside POSTLAIN scope.

GitHub counterparts: `cloudflare/lingua/worker.mjs`, `services/continuum-worker/src/index.js`, `services/diagnostics-worker/src/index.js`, `services/youtube-worker/src/index.js`.

## Verified production evidence

[POSTLAIN LINGUA run 46332273281](https://github.com/postlainmusic/KL7-PanVK1/actions/runs/46332273281): full locale matrix success, online en/vi Ed25519 signatures match Android pinned public trust anchor. **Other Workers were not end-to-end exercised as part of GEN01.**

## Open operational gates / Vẫn cần làm

1. Specify each Worker's endpoint/API version, authenticated principal, rate limit, retention period, failure mode and offline fallback.
2. Classify personal telemetry and local game metadata. Never upload user-owned media or sensitive file content by default.
3. Review GitHub token scope bound to diagnostics and signing key rotation, without exporting secret values.
4. Diagnose Cloudflare Continuum production OTA only after GitHub Release permission [#11](https://github.com/postlainmusic/KL7-PanVK1/issues/11) is resolved.
5. Cloud should stay **optional for launcher boot**. No D1/R2/DO/paid service expansion is justified by Phase 01 alone.
