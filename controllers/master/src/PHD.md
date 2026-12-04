# Master implementation map

- `controller.cpp`: single control-plane implementation; no periodic polling, dedicated threads or render/input hooks. Registry uses transparent lookup, full dependency plans cache until registry/capability change, selected activations resolve the requested closure, callbacks run without registry locks. Reconcile is caller-event-driven and applies bounded runtime budgets through the Foundation C ABI.

- Failed start/shutdown keeps a pending-cleanup flag and retains the handle until quiescence and successful cleanup; no rollback shutdown is performed after a failed idle wait. Capability changes invalidate cached adaptive observations.

- Lifecycle operations retain ownership when `stop`, Foundation quiescence or `shutdown` fails; successful `stop` is never repeated during a cleanup retry. Optional dependency edges do not force consumer stop on capability revocation. Denied adaptive decisions reduce owned Foundation limits rather than preserving stale high budgets.
- Suspension/resumption is synchronous and dependency-ordered; recovery evaluates caller-supplied backoff/safety gates and never starts a timer.

- Effective capability masks are published fail-closed before attempting revocation shutdown, including when a callback fails. Replaying the same mask retries incomplete stop; idempotent activation/resumption checks the current dependency-capability plan rather than trusting stale ACTIVE state.

- `ingest_capabilities` accepts monotonic externally observed generations and an effective AND mask; repeated identical observations retry incomplete stops. Legacy raw masks clear detailed observation provenance. Required reverse dependents are indexed on first use instead of rebuilt for every selective stop/suspend.
- `stop_one` refuses a no-op success while pending shutdown cleanup exists; `stop_all` remains the owner of deferred cleanup retry.

- `stop_one_impl` shares teardown logic for old synchronous stop and ABI 1.4 timed stop, preserving borrowed resources after timeout.

- An atomic_flag arbitrates entry into C API operations without spinning, waiting or holding a mutex across callbacks; internal composed calls do not reacquire it. Legacy destroy and checked destroy preserve their pointer lifetime contracts. The registered module count has an atomic snapshot.

- `run_plan_parallel` groups modules by topological dependency depth, submits independent level jobs to the existing Foundation task pool, and waits for tracked results before committing states or rolling back newly activated modules. Callback count is atomic; public operation admission remains nonblocking.

- `unregister_module` builds replacement metadata/registry transactionally before teardown, validates registered required dependents, quiesces Foundation and removes a stopped module while remapping surviving indices. `register_module` now permits adding modules during activity; caches and atomic counts are refreshed.
