# Module contract rules

This component owns only the C-compatible metadata, callbacks, and dependency interface used by POSTLAIN module orchestration. It may include Foundation C ABI types but must never link or include the Master Controller implementation.

- Treat `plm_module_descriptor` as a fixed versioned C contract. Changes to field layout or borrowing rules require explicit compatibility decisions.
- Module IDs, versions, dependencies and capability flags are validated by Controller registration/activation. IDs and dependency arrays are copied at registration; callback functions and user pointers are borrowed.
- Module `initialize`, `start`, `stop`, `shutdown` callbacks are synchronous. A failed initialization or start can trigger best-effort shutdown even for partial initialization.
- Module authors must retain callback/user lifetime throughout registration, activation, stop, rollback and destruction. Master's nonblocking operation arbitration does not replace caller ownership and lifetime coordination.
- This contract is not a dynamic loader, package signer, sandbox or user-visible module.

- ABI 1.1 only appends callback pointers; accept legacy 1.0 prefix sizes safely. Suspend keeps initialized resources; resume does not reinitialize. A suspended module can still receive stop/shutdown during final cleanup.
