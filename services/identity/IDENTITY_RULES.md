# Identity policy component rules
- Require trusted external cryptographic verification of canonical signed wire before deciding any entitlement.
- Never include fake verifier in production, raw device identifiers, embedded private keys or claim complete authentication.
- Enforce 7/15/30/60/365 day offline windows, paid cutoff, device/platform binding and anti-rollback policy.
- Real POSTLAIN ID app/backend integration is separate and needs verified production provider.
