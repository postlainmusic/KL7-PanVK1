# Ecosystem shared execution kernel

- `abi/postlain_ecosystem.h`: bounded C99 ABI 1.0 for owner-scoped record store, capability envelope, consent/network controls and approval-gated event actions.
- `src/ecosystem.cpp`: no worker, no polling, explicit event queue, compare-and-swap revision, audit ring and bounded retries; production backends remain authoritative for identity/entitlement/payment.
- Domain-specific policy lives under `framework/ecosystem/domains/`, with explicit evidence and external gates.

- `abi/postlain_ecosystem_local.h`, `src/ecosystem_local.cpp`: bounded catalog/search/rules/notifications, no filesystem/network/OS notifications.
