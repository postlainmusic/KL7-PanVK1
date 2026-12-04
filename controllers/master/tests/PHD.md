# Master tests map

- `controller_test.c`: C-side ABI negotiation, dependency version/capability/cycle validation, deterministic activation, rollback and reverse shutdown against real Foundation. New Controller ABI 1.1 negotiation is covered.

- Includes failed-start/failed-active-shutdown retry checks proving cleanup does not double-stop and checked destruction preserves a live handle on error.
