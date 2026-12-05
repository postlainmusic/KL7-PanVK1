# Cloudflare Pages Functions native endpoint source

- `_lib/`: private reusable Google ID token verifier, challenge/session/lease/phone operations, never a public static asset.
- `api/native/`: seven owner-deployable endpoint routes for POSTLAIN native app. Requires first-party host, D1 migration, OAuth allowlist and Ed25519 signing key. No production deploy performed.
