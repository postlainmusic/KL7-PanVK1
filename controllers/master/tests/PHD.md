# Master tests map

- `controller_test.c`: C-side ABI negotiation, dependency version/capability/cycle validation, deterministic activation, rollback and reverse shutdown against real Foundation. New Controller ABI 1.1 negotiation is covered.

- Includes failed-start/failed-active-shutdown retry checks proving cleanup does not double-stop and checked destruction preserves a live handle on error.

- Covers failed selective stop and shutdown retries, live capability revocation, optional dependency retention, ABI 1.0 descriptor layout, ABI 1.2 suspension/resumption and externally triggered module recovery.

- A failed capability-revocation stop retains accurate capability snapshots, rejects stale activation and recovers by replaying the unchanged capability mask.

- Covers ABI 1.3 observation input/readback, permission and unknown-bit revocation, stale/conflicting generation rejection, retry on the same generation, reverse-index invalidation on registration and pending-cleanup rejection for selective stop.

- ABI minor negotiation checks now accept the supported 1.4 function table and reject 1.5. Older ABI 1.0–1.3 paths stay exercised.

- C ABI version negotiation now exercises minor 1.5 while ensuring 1.6 is rejected.

- C ABI smoke accepts minor 1.6 and rejects 1.7; duplicate registration while active remains an error, while registering a different new module is permitted.
