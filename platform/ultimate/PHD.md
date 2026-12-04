# Platform Ultimate orchestration
- `postlain_ultimate_runtime.h`: independent C99 ABI for synchronous, owner-serialized resource admission/work execution, memory budgets, event-driven lifecycle and observability.
- `postlain_ultimate_runtime.cpp`: zero-background-thread caller-driven adaptive admission, thermal recovery cooldown, quota/deadline enforcement, explicit memory ledger, callback fault containment and fail-closed stale observations.
- `ULTIMATE_RULES.md`: local safety and provenance rules.

- ABI 1.1 adds `plu_alloc` / `plu_free`: real caller-owned heap payloads with session-scoped pointer validation, cumulative live/peak accounting, memory budget enforcement, unknown metadata overhead disclosed, and checked refusal to destroy with outstanding allocations.

- ABI v1.2: `plu_execute_buffered` reserves real session-owned scratch and releases it on callback success/failure/exception, and `plu_last_execution` returns measured callback wall time and public thread CPU clock when supported. Quota reflects actual admitted fraction after epoch limits. Tiny allocations allocate at least the full header object size to avoid ASan out-of-bounds.

- Fault-hardened execution: admitted work units are charged against epoch quota even when the callback fails or throws. Completion and failed unit totals remain disjoint, avoiding a retry storm from broken workloads.
