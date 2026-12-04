# Platform Ultimate orchestration
- `postlain_ultimate_runtime.h`: independent C99 ABI for synchronous, owner-serialized resource admission/work execution, memory budgets, event-driven lifecycle and observability.
- `postlain_ultimate_runtime.cpp`: zero-background-thread caller-driven adaptive admission, thermal recovery cooldown, quota/deadline enforcement, explicit memory ledger, callback fault containment and fail-closed stale observations.
- `ULTIMATE_RULES.md`: local safety and provenance rules.

- ABI 1.1 adds `plu_alloc` / `plu_free`: real caller-owned heap payloads with session-scoped pointer validation, cumulative live/peak accounting, memory budget enforcement, unknown metadata overhead disclosed, and checked refusal to destroy with outstanding allocations.

- ABI v1.2: `plu_execute_buffered` reserves real session-owned scratch and releases it on callback success/failure/exception, and `plu_last_execution` returns measured callback wall time and public thread CPU clock when supported. Quota reflects actual admitted fraction after epoch limits. Tiny allocations allocate at least the full header object size to avoid ASan out-of-bounds.

- Fault-hardened execution: admitted work units are charged against epoch quota even when the callback fails or throws. Completion and failed unit totals remain disjoint, avoiding a retry storm from broken workloads.

- Unified Coordinator ABI 1.0: `postlain_unified_coordinator.h/.cpp` is one caller-owned synchronous tick loop spanning CPU, GPU, render and I/O requests. Fresh public thermal/memory observations pass through the existing Ultimate admission contract; shared decisions apply callback-lane wall-time budgets, optional owner-estimated energy budget, explicit battery and RAM headroom, stable-ID fairness, resource quotas and fault circuit cooldown, then record callback wall/thread CPU, scratch owner allocations and success/fail states. No extra thread, OS scheduler change, GPU governor control, or unbounded user code cancellation.
- Circuit breaker records consecutive callback faults by job ID, defers further calls until the owner-clock cooldown elapses, and re-enters only when a later callback succeeds. This is logical fault recovery, **not isolation of a crashing/hung native callback**. OS process isolation must be provided by a separate explicitly authorized host process boundary.
- `plu_coord_result` metrics have provenance: only synchronous callback wall/thread CPU are observed. Energy usage is an owner estimate, battery terminal power is an external observation used for conservative advisory scaling and cannot be attributed to the GPU, module or process.

- Coordinator safety revision: preserve cooling circuit-breaker identities during capped slot recycling; reject noncritical fixed scratch exceeding public OS RAM headroom; under an enabled model-energy budget, defer interactive/optional jobs with no owner cost model; round positive fractional modeled microjoules upward. C ABI layout unchanged.
