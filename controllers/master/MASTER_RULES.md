# Master Controller local rules

Master owns registry, Foundation context, versioned C control API, on-demand reconcile, lifecycle transactions, selective activation/stop and rollback. Never intercept a render/input path.

- All module callbacks and userdata are borrowed; owner retains them until all tasks and callbacks quiesce. Master rejects concurrently admitted public operations using a no-wait atomic gate. Caller still coordinates destruction and borrowed userdata lifetime.
- Registration is bounded (10,000 modules, 100,000 dependencies, 1,024 dependencies per module, 256 bytes per ID).
- Activate dependencies first; stop dependents before prerequisites. Failed start must clean up partial resources and roll back newly started modules, preserving prior active modules.
- Invoke callbacks outside any lock. Do not recursively mutate Controller from a callback; never destroy from callback/worker.
- Checked destruction may refuse to free while work is active; deadline bounds Foundation waits, not arbitrary user callback duration. Legacy void destroy is blocking by contract.
- Apply resource decisions only to owned Foundation context; no OS privileges, forced suspension, root, GPU controls or separate scheduler.
- Keep ABI C99 compatible; extend tables only by appending, and preserve error semantics.

- A failed shutdown does not prove resource release. Preserve pending cleanup and retry it after quiescence; do not free borrowed resources or invoke stop twice. Capability changes invalidate cached adaptive decisions.

- When observed capability bits are revoked, publish the effective mask and invalidate plans immediately, even if a module cannot stop. Retain callback/user ownership, reject activation on unavailable dependency closures, and allow retrying the same mask to complete containment. Never claim a failed stop has cancelled uncooperative work.

- Accept observed capability snapshots only through explicit host events. Validate monotonic generation and same-generation payload consistency, publish effective known/hardware/OS/permission/runtime intersections, and never guess missing permissions. An unchanged observation may retry a failed callback. Reverse dependency index is lazy, version-correct, and invalidated on registration.

- Parallel activation is explicitly opt-in. Never run module callbacks in parallel unless the caller guarantees independent callback/userdata thread safety. Stage by dependency level; observe Foundation worker/queue budgets, await tracked job completion before state mutation, rollback only newly started modules, and never start a Controller-owned background worker.

- Hot register may append independent modules while others stay active. Unregister refuses removal of any provider with registered required consumers, quiesces actual Foundation work, and never removes a module after failed stop/shutdown. Rebuild all replacement metadata/index allocations before side-effecting callbacks; preserve active IDs and atomic registered-count semantics.
