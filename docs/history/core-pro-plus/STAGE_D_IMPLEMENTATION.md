# CORE PRO+ Stage D · Connected contract foundation (Phase 13–16)

**Not 80% completion.** No user account, messaging transport, authenticated WebRTC, social feed, durable cloud sync or secure device pairing has been deployed.

### Source-level components
- Phase 13: versioned cross-platform protocol negotiation with incompatibility refusal, local-only by default.
- Phase 14: bounded in-memory, idempotent control event outbox with exponential retry scheduling. No user message payload, no background network or durable delivery claim.
- Phase 15: presence defaults OFF and requires user consent plus authenticated account. Privacy revocation is immediate in the local policy. This is not a social graph implementation.
- Phase 16: time-bounded handoff *validation contract* requires explicit consent plus externally verified device proof. It does not implement cryptographic pairing or actual media handoff.
- Realtime state machine defaults DISABLED, uses bounded reconnect and refuses connection without consent/authenticated identity/resource budget. **No socket is created** by this contract.

### Cloudflare inventory (connector read-only verification)
- Existing Workers: postlain-continuum, postlain-diagnostics, postlain-cinema-api. Bindings remain unchanged.
- CONTINUUM has KV FIRMWARE and private signing secret. Diagnostics has KV STATE and a private GitHub token. Cinema has a private API key. Binding *names* were inspected, no secret values requested or stored.
- Existing Workers configured with compatibility_date 2025-01-01 for CONTINUUM/Diagnostics and 2026-11-28 for Cinema. Changes should be staged and tested before bumping compatibility_date, not silently changed.
- A new D1/DO/R2 service was **not** created. Existing unrelated D1 databases are not repurposed.
- Sign-in/identity, encrypted message storage, anti-abuse protections, consent, server-side authorization and data retention policy are prerequisites before social/chat/voice can go live.
- Future room-level realtime can use Durable Objects WebSocket hibernation when actual live rooms exist: https://developers.cloudflare.com/durable-objects/best-practices/websockets/
- Production OTA/firmware routes remain untouched.

### Security hardening
- GitHub v* production tags are now blocked in the existing APK workflow while the development signing key is public; development OTA channel continues to function. Issue #6 still requires approved key migration with installed-device upgrade continuity.

Acceptance pending: standalone contract CI, Android APK CI, KL7 physical testing, privacy/security review, opt-in cloud E2E testing and cost verification. Tracker: #9.
