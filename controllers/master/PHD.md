# Master Controller map

- `postlain_controller.h`: C99 controller API table, opaque handle, static module registration, activate, reverse stop, state queries.
- `src/controller.cpp`: actual Controller lifetime, Foundation context, metadata copies, callback dispatch, rollback and reverse shutdown.
- `tests/controller_test.c`: C translation unit integration checks for ABI negotiation, ordering, missing/optional/incompatible dependencies, cycles, capabilities, duplicate registration, rollback and states.
- `MASTER_RULES.md`: Controller ownership and lifecycle safety.
