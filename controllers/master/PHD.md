# Master Controller map

- `postlain_controller.h`: versioned C99 Master ABI 1.0 prefix + 1.1 appended selective activation, bounded shutdown, snapshot, budget, event-triggered reconcile functions.
- `src/controller.cpp`: runtime Controller ownership, Foundation context configured for lazy workers, registry/metadata index, cached plan, rollback with deferred cleanup on failure, selective stop, adaptive reconciliation.
- `tests/controller_test.c`: C ABI and legacy lifecycle integration regression.
- `MASTER_RULES.md`: ownership, callback and safety boundaries.

- ABI 1.2 adds event-triggered `suspend_one`, `resume_one` and policy-gated `recover_one`. Selective stop preserves failed callbacks for retry; capability revocation safely stops required dependents before publishing the effective bitmask.

- ABI 1.3 integrates generation-tagged host capability snapshots (known/hardware/OS/permissions/runtime) and on-demand observation readback; new permissions never invented. Required reverse dependency graph is now lazily cached and invalidated on registration.

- ABI 1.4: optional `stop_one_for` reuses selective dependency-safe cleanup with an explicit Foundation idle deadline.

- Public operations now use a no-wait atomic admission gate for safe single-mutator coordination. Concurrent queries return INVALID_STATE, while count is atomically readable. Caller owns handle lifetime.

- ABI 1.5 introduces explicit `activate_all_parallel(max_parallelism)` for independent callback-safe modules, using currently approved Foundation worker and pending-task budgets; legacy activation remains serial.

- ABI 1.6 adds on-demand hot-unregistration with required-dependent safety, optional-consumer retention and failure-retry ownership; new modules may register while independent modules stay active.

- Same-generation reconciliation now rejects conflicting observation payloads (including time and policy); cached replay remains allocation-free. The externally supplied generation is immutable.
