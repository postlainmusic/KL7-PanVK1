# Native identity backend source, not deployed

- `functions/_lib/native_security.mjs`: bounded body parser, atomic hash utilities, Google RS256 JWKS/nonce/issuer/audience verification and Ed25519 compact JWS lease signer with required server-bound key.
- `functions/_lib/native_identity.mjs`: exported Pages-compatible API handlers for native nonce issue/exchange, bearer session/profile/logout, server-owned signed entitlement and private service-binding phone verification. Requires explicit owner-controlled mount into separately deployed website and D1 migration.
- `migrations/0003_native_ecosystem.sql`: new nonce/session/entitlement D1 tables and phone verified timestamp, migration NOT APPLIED.
- No production Secrets, D1, Workers, website or user data was modified. `GOOGLE_CLIENT_SECRET` website OAuth code remains untouched. This code must be security reviewed before deployment; source presence is not evidence of functioning native login.

- `functions/api/native/`: exact Cloudflare Pages route adapters. Deploy by owner-approved copy/merge of this source tree into the separate website `functions` directory, not from this core library build. Must review migration, secrets, rate limits and web API compatibility before deployment.
