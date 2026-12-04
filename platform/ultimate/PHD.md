# Platform Ultimate orchestration
- `postlain_ultimate_runtime.h`: independent C99 ABI for synchronous, owner-serialized resource admission/work execution, memory budgets, event-driven lifecycle and observability.
- `postlain_ultimate_runtime.cpp`: zero-background-thread caller-driven adaptive admission, thermal recovery cooldown, quota/deadline enforcement, explicit memory ledger, callback fault containment and fail-closed stale observations.
- `ULTIMATE_RULES.md`: local safety and provenance rules.

- ABI 1.1 adds `plu_alloc` / `plu_free`: real caller-owned heap payloads with session-scoped pointer validation, cumulative live/peak accounting, memory budget enforcement, unknown metadata overhead disclosed, and checked refusal to destroy with outstanding allocations.
