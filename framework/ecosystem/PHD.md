# Ecosystem shared execution kernel

- `abi/postlain_ecosystem.h`: bounded C99 ABI 1.0 for owner-scoped record store, capability envelope, consent/network controls and approval-gated event actions.
- `src/ecosystem.cpp`: no worker, no polling, explicit event queue, compare-and-swap revision, audit ring and bounded retries; production backends remain authoritative for identity/entitlement/payment.
- Domain-specific policy lives under `framework/ecosystem/domains/`, with explicit evidence and external gates.

- `abi/postlain_ecosystem_local.h`, `src/ecosystem_local.cpp`: bounded catalog/search/rules/notifications, no filesystem/network/OS notifications.

- `abi/postlain_ecosystem_trust.h`, `src/ecosystem_trust.cpp`: trusted-provider signed token ingestion, no unsigned grant of paid capability, crypto provider and sync conflict logic.

- `abi/postlain_ecosystem_distribution.h`, `src/ecosystem_distribution.cpp`: signed Theme/Extension/Update record admission and OS-consented update planning, not a marketplace or install manager.

- `abi/postlain_ecosystem_social.h`, `src/ecosystem_social.cpp`: caller-observed social presence and explicit consent-limited device handoff, never implicit remote control.

- `abi/postlain_ecosystem_governance.h`, `src/ecosystem_governance.cpp`: sandbox-only ledger and client-management approval planning. Real payment and server role validation require approved external integration.

- `android/`: Android public SDK native Google sign-in, notifications and OS-consented installer adapters, not a product shell or deployed backend.

- `abi/postlain_ecosystem_orchestration.h`, `src/ecosystem_orchestration.cpp`: approval-aware synchronization and rules-first inference without network/AI provider calls.

- Local ABI1.1 adds provider format/thumbnail consent capability declarations and accessible search labels. Actual thumbnail I/O is host-authorized.

- Ecosystem ABI1.1 adds explicit verified-host action authorization and retry/circuit status. No self-issued server grants.

- `abi/postlain_ecosystem_identity.h`, `src/ecosystem_identity.cpp`: server-confirmed immutable username and guest transfer/recovery audit source, not a backend.

- Source-only handoff 2026-12-05: Android and backend credential proof, signed entitlement verifier/issuer, phone provider, and release qualification remain external/integration blockers. 71 Group2 tracker lines mapped, 4 BLOCKED, zero VERIFIED.

- `backend/`: substantive standalone native login/lease/phone verification server-source that requires owner-approved mount and database migration in separately deployed website, NOT deployed.

- Android source includes actual HTTPS native session client and Ed25519 verifier; no APK host or deployed API routes. No client-issued entitlement.

- Backend native scripts are stored inside the nonpublic `backend/functions/_lib` and exposed only through seven opt-in Pages functions when separately deployed.

- 2026-12-05 75/75 source-mapped, including server/native signed Identity/Entitlement, consented phone provider and 29-gate release script. Source status is NOT service/OS/production qualification.
