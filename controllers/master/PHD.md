# Master Controller map

- `postlain_controller.h`: versioned C99 Master ABI 1.0 prefix + 1.1 appended selective activation, bounded shutdown, snapshot, budget, event-triggered reconcile functions.
- `src/controller.cpp`: runtime Controller ownership, Foundation context configured for lazy workers, registry/metadata index, cached plan, rollback with deferred cleanup on failure, selective stop, adaptive reconciliation.
- `tests/controller_test.c`: C ABI and legacy lifecycle integration regression.
- `MASTER_RULES.md`: ownership, callback and safety boundaries.
